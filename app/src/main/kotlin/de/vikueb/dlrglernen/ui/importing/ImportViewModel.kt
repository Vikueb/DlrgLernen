package de.vikueb.dlrglernen.ui.importing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.data.bundled.BundledDeckSync
import de.vikueb.dlrglernen.di.DefaultDispatcher
import de.vikueb.dlrglernen.domain.format.DeckFormat
import de.vikueb.dlrglernen.domain.format.DeckParseResult
import de.vikueb.dlrglernen.domain.importing.ImportTarget
import de.vikueb.dlrglernen.domain.importing.importTarget
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.domain.merge.MergeResult
import de.vikueb.dlrglernen.domain.merge.mergeDeck
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.ui.decks.DeckMessage
import de.vikueb.dlrglernen.ui.decks.DeckMessages
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

/** What the import screen can ask its view model to do. */
interface ImportActions {
    /** Reads another file (the user picked it again). */
    fun load(uri: String)

    fun selectCategory(category: DeckCategory)

    /** Imports a new deck or a copy, or moves on to the merge choice; after a failure it tries again. */
    fun confirm()

    fun selectStrategy(strategy: ImportStrategy)

    /** Applies the selected merge (or closes if it changes nothing); after a failure it tries again. */
    fun merge()

    fun backToPreview()
}

/**
 * Imports a deck file the user picked: read (capped, on IO), decode (on [default]), find the target by deck id once
 * the bundled decks are known, show a preview, and save only after confirmation, in one repository transaction.
 */
@HiltViewModel(assistedFactory = ImportViewModel.Factory::class)
class ImportViewModel
    @AssistedInject
    constructor(
        @Assisted uri: String,
        private val reader: DocumentReader,
        private val decks: DeckRepository,
        private val bundledDeckSync: BundledDeckSync,
        private val messages: DeckMessages,
        private val format: DeckFormat,
        @param:DefaultDispatcher private val default: CoroutineDispatcher,
    ) : ViewModel(),
        ImportActions {
        /** Takes the route's raw URI; only `content://` is read. */
        @AssistedFactory
        interface Factory {
            fun create(uri: String): ImportViewModel
        }

        private val mutableState = MutableStateFlow<ImportUiState>(ImportUiState.Reading)
        val state: StateFlow<ImportUiState> = mutableState.asStateFlow()
        private var loading: Job? = null

        init {
            load(uri)
        }

        override fun load(uri: String) {
            loading?.cancel()
            mutableState.value = ImportUiState.Reading
            loading = viewModelScope.launch { mutableState.value = read(uri) }
        }

        override fun selectCategory(category: DeckCategory) =
            mutableState.update { if (it is ImportUiState.Preview && it.save != SaveState.SAVING) it.copy(category = category) else it }

        override fun confirm() {
            val preview = state.value as? ImportUiState.Preview ?: return
            if (preview.save == SaveState.SAVING) return
            val deck = preview.deck
            when (val target = preview.target) {
                ImportTarget.New -> save { createUserDeck(deck, deck.id, deck.title, preview.category) }
                is ImportTarget.Copy -> save { createUserDeck(deck, target.id, target.title, preview.category) }
                is ImportTarget.Merge -> openMerge(preview, target)
            }
        }

        override fun selectStrategy(strategy: ImportStrategy) =
            mutableState.update { if (it is ImportUiState.Merging && it.save != SaveState.SAVING) it.copy(selected = strategy) else it }

        override fun merge() {
            val merging = state.value as? ImportUiState.Merging ?: return
            val option = merging.selectedOption ?: return
            if (merging.save == SaveState.SAVING) return
            if (!option.changes) {
                mutableState.value = ImportUiState.Done
                return
            }
            val preview = merging.preview
            save {
                // Recomputed in the transaction: the deck may have changed since the options were shown.
                decks
                    .update(preview.deck.id) { stored ->
                        check(stored.origin == Deck.Origin.USER) { "a file is never merged into a bundled deck" }
                        merged(stored, preview.deck, option.strategy, preview.category)
                    }?.let { DeckMessage.Updated(it.deck.title) }
                    ?: createUserDeck(preview.deck, preview.deck.id, preview.deck.title, preview.category)
            }
        }

        override fun backToPreview() =
            mutableState.update { if (it is ImportUiState.Merging && it.save != SaveState.SAVING) it.preview else it }

        private suspend fun read(uri: String): ImportUiState =
            when (val document = reader.readText(uri, format.limits.maxInputBytes)) {
                TextDocument.TooLarge -> {
                    ImportUiState.TooLarge
                }

                TextDocument.NotText -> {
                    ImportUiState.NotText
                }

                TextDocument.Unreadable -> {
                    ImportUiState.Unreadable
                }

                is TextDocument.Text -> {
                    suspendRunCatching { withContext(default) { format.decode(document.text) } }
                        .fold(onSuccess = { decoded(it) }, onFailure = {
                            Timber.e(it, "Cannot decode the deck file")
                            ImportUiState.Unreadable
                        })
                }
            }

        private suspend fun decoded(result: DeckParseResult): ImportUiState =
            when (result) {
                is DeckParseResult.Failure -> {
                    ImportUiState.Invalid(result.errors)
                }

                is DeckParseResult.Success -> {
                    suspendRunCatching { preview(result.deck) }.getOrElse {
                        Timber.e(it, "Cannot check the imported deck against the stored decks")
                        ImportUiState.Unreadable
                    }
                }
            }

        private suspend fun preview(deck: ImportedDeck): ImportUiState {
            val assetIds = bundledAssetIds() ?: return ImportUiState.BundledUnavailable
            val target = importTarget(deck, decks.observeSummaries().first(), assetIds)
            val category = (target as? ImportTarget.Merge)?.stored?.category ?: deck.category
            return ImportUiState.Preview(deck, target, category)
        }

        /**
         * Waits until the bundled decks are synced: only then are all reserved ids known. Null if the sync failed: a
         * file could then take the id of a shipped deck that never got installed.
         */
        private suspend fun bundledAssetIds(): List<DeckId>? =
            (bundledDeckSync.state.first { it != BundledDeckSync.State.Running } as? BundledDeckSync.State.Done)?.report?.assetIds

        private fun openMerge(
            preview: ImportUiState.Preview,
            target: ImportTarget.Merge,
        ) = save(onDone = { it }) {
            val stored = decks.deck(target.stored.id)
            if (stored == null) {
                preview.copy(target = ImportTarget.New)
            } else {
                val options =
                    withContext(default) {
                        MERGE_ORDER.map { strategy ->
                            val result = merged(stored, preview.deck, strategy, preview.category)
                            MergeOption(strategy, result.summary, changes = result.changes(stored))
                        }
                    }
                ImportUiState.Merging(preview, StoredDeckInfo(stored.title, stored.activeCards.size, stored.version), options)
            }
        }

        private suspend fun createUserDeck(
            deck: ImportedDeck,
            id: DeckId,
            title: String,
            category: DeckCategory,
        ): DeckMessage {
            decks.create(Deck(id, title, deck.description, deck.version, Deck.Origin.USER, deck.cards, category, deck.passPercent))
            return DeckMessage.Imported(title)
        }

        private fun save(write: suspend () -> DeckMessage) =
            save(onDone = {
                messages.post(it)
                ImportUiState.Done
            }, write)

        /** Marks the current step as saving, runs [work] and shows its outcome; a failure leaves the data unchanged. */
        private fun <T> save(
            onDone: (T) -> ImportUiState,
            work: suspend () -> T,
        ) {
            mutableState.update { it.withSave(SaveState.SAVING) }
            viewModelScope.launch {
                suspendRunCatching { work() }.fold(
                    onSuccess = { mutableState.value = onDone(it) },
                    onFailure = {
                        Timber.e(it, "Cannot save the imported deck")
                        mutableState.update { state -> state.withSave(SaveState.FAILED) }
                    },
                )
            }
        }

        private companion object {
            val MERGE_ORDER = listOf(ImportStrategy.EXTEND, ImportStrategy.UPDATE, ImportStrategy.REPLACE)
        }
    }

/**
 * The merge as the import applies it: EXTEND keeps the stored version and category, the others take the file's
 * version and the chosen [category].
 */
private fun merged(
    stored: Deck,
    file: ImportedDeck,
    strategy: ImportStrategy,
    category: DeckCategory,
): MergeResult =
    if (strategy == ImportStrategy.EXTEND) {
        mergeDeck(stored, file, strategy, stored.version, stored.category)
    } else {
        mergeDeck(stored, file, strategy, file.version, category)
    }

/** False if applying this result would leave [stored] as it is (card order aside). */
private fun MergeResult.changes(stored: Deck): Boolean =
    summary.added + summary.updated + summary.archived + summary.removed > 0 || deck.copy(cards = stored.cards) != stored

private fun ImportUiState.withSave(save: SaveState): ImportUiState =
    when (this) {
        is ImportUiState.Preview -> copy(save = save)
        is ImportUiState.Merging -> copy(save = save)
        else -> this
    }
