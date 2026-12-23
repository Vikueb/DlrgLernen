package de.vikueb.dlrglernen.ui.generate

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ai.ModelPricing
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.ai.AiSettings
import de.vikueb.dlrglernen.domain.ai.GeminiConsent
import de.vikueb.dlrglernen.domain.generation.CardMix
import de.vikueb.dlrglernen.domain.generation.DeckGenerator
import de.vikueb.dlrglernen.domain.generation.GenerationEvent
import de.vikueb.dlrglernen.domain.generation.GenerationJob
import de.vikueb.dlrglernen.domain.generation.GenerationJobStore
import de.vikueb.dlrglernen.domain.generation.GenerationRequest
import de.vikueb.dlrglernen.domain.generation.GenerationSource
import de.vikueb.dlrglernen.domain.generation.JobDocument
import de.vikueb.dlrglernen.domain.generation.JobProgress
import de.vikueb.dlrglernen.domain.generation.MAX_GENERATED_CARDS
import de.vikueb.dlrglernen.domain.generation.SourceSize
import de.vikueb.dlrglernen.domain.generation.chunkText
import de.vikueb.dlrglernen.domain.generation.estimateGeneration
import de.vikueb.dlrglernen.domain.generation.newDeckId
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.domain.merge.mergeDeck
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.TextField
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.security.SecretStore
import de.vikueb.dlrglernen.ui.decks.DeckMessage
import de.vikueb.dlrglernen.ui.decks.DeckMessages
import de.vikueb.dlrglernen.ui.importing.AttachResult
import de.vikueb.dlrglernen.ui.importing.SaveState
import de.vikueb.dlrglernen.ui.importing.SourceAttacher
import de.vikueb.dlrglernen.ui.importing.SourceDocument
import de.vikueb.dlrglernen.ui.importing.SourceReadResult
import de.vikueb.dlrglernen.ui.importing.SourceReader
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/** What the generation screen can ask its view model to do. */
interface GenerateActions {
    /** Reads another document instead; only before a run. */
    fun load(uri: String)

    fun setTitle(title: String)

    fun setCategory(category: DeckCategory)

    fun setTarget(target: GenerateTarget)

    fun setModel(model: AiModelChoice)

    fun setCardMix(mix: CardMix)

    /** Sends the document: the only step that leaves the device. */
    fun start()

    /** Continues a paused run at its chunk. */
    fun retry()

    /** Continues a stored job (F.13) at its chunk. */
    fun resume()

    /** Records the confirmation of Google's Gemini terms (`termsRequired` of setup and resume). */
    fun confirmTerms()

    /** Stops the run (if any) and reviews the cards made so far, or closes if there are none. */
    fun reviewSoFar()

    /** Stops and closes without saving. */
    fun discard()

    fun toggle(id: CardId)

    fun selectAll(selected: Boolean)

    /** Replaces question and answer (QA) or explanation (MC) of a card; invalid texts are ignored. */
    fun edit(
        id: CardId,
        question: String,
        answer: String,
    )

    /** Saves a new deck, or asks to confirm adding to an existing one; after a failure it tries again. */
    fun save()

    fun confirmAdd()

    fun cancelAdd()
}

/** Describes a deck created from a document, in the user's language. */
fun interface DeckDescriber {
    fun describe(
        documentName: String,
        date: LocalDate,
    ): String
}

class ResourceDeckDescriber
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : DeckDescriber {
        override fun describe(
            documentName: String,
            date: LocalDate,
        ): String = context.getString(R.string.generate_description, documentName, date.format(DateTimeFormatter.ofPattern("d.M.yyyy")))
    }

/**
 * Creates cards from a document (5.2/5.3): read and estimate locally, generate after "Karten erstellen", review and
 * save only after confirmation. The run lives in the view model (rotation, short app switches) and its cards only in
 * memory; a PDF's private copy is deleted when the view model is cleared.
 */
@HiltViewModel(assistedFactory = GenerateViewModel.Factory::class)
class GenerateViewModel
    @AssistedInject
    constructor(
        @Assisted uri: String,
        private val reader: SourceReader,
        private val generator: DeckGenerator,
        private val decks: DeckRepository,
        private val aiSettings: AiSettings,
        private val secretStore: SecretStore,
        private val messages: DeckMessages,
        private val describer: DeckDescriber,
        private val clock: Clock,
        private val attacher: SourceAttacher,
        private val jobs: GenerationJobStore,
        private val files: JobDocumentFiles,
        private val geminiConsent: GeminiConsent,
    ) : ViewModel(),
        GenerateActions {
        @AssistedFactory
        interface Factory {
            fun create(uri: String): GenerateViewModel
        }

        private val mutableState = MutableStateFlow<GenerateUiState>(GenerateUiState.Reading)
        val state: StateFlow<GenerateUiState> = mutableState.asStateFlow()

        private var document: SourceDocument? = null
        private var run: Job? = null
        private var setup: GenerateUiState.Setup? = null
        private var deckId: DeckId? = null

        /** What the run made so far; its next chunk is set only when it is recorded. */
        private var progress = JobProgress()
        private val cards get() = progress.cards
        private var limitReached = false
        private var reading: Job? = null

        /** Where the current run started. */
        private var firstChunk = 0

        private val recorder = JobRecorder(jobs, files, viewModelScope)

        /** The deck the reviewed cards are added to, once that was asked for. */
        private var addingTo: DeckChoice? = null

        /** Retries per chunk index: each one uploads and caches a PDF again, so they are limited. */
        private val retries = mutableMapOf<Int, Int>()

        init {
            load(uri)
        }

        override fun load(uri: String) {
            val current = state.value
            if (current !is GenerateUiState.Setup && current !is GenerateUiState.Unusable && current != GenerateUiState.Reading) return
            mutableState.value = GenerateUiState.Reading
            reading?.cancel()
            reading = viewModelScope.launch { mutableState.value = if (uri == RESUME_JOB_URI) restore() else read(uri) }
        }

        /** The stored job, ready to continue (or to review, if every chunk is done). */
        private suspend fun restore(): GenerateUiState {
            val unreadable = GenerateUiState.Unusable(SourceProblem.JOB_UNREADABLE)
            val gone = GenerateUiState.Unusable(SourceProblem.JOB_GONE)
            val job = suspendRunCatching { jobs.job() }.getOrElse { return unreadable } ?: return gone
            val doc =
                suspendRunCatching { jobs.document { files.restore(job.document, it) } }
                    .onFailure { Timber.e(it, "Cannot read the job document") }
                    .getOrElse { return unreadable } ?: return gone
            if (chunkCount(doc) != job.chunks) {
                // Chunked differently since (an update): the stored progress would point to other pages or sections.
                suspendRunCatching { jobs.discard() }
                return gone
            }
            document = doc
            deckId = job.deckId
            progress = job.progress
            recorder.restored()
            val provider = job.selection.provider
            val hasKey = suspendRunCatching { secretStore.hasApiKey(provider).first() }.getOrDefault(false)
            val termsRequired = termsRequired(provider)
            val info = DocumentInfo(job.document.name, job.document.pages, job.document.chars)
            val size = info.size(job.chunks)
            val existing =
                job.existing?.let { id ->
                    val choices = suspendRunCatching { decks.observeSummaries().first() }.getOrDefault(emptyList())
                    choices.find { it.id == id }?.let { DeckChoice(it.id, it.title, it.origin) }
                        ?: DeckChoice(id, job.existingTitle ?: job.title, Deck.Origin.USER)
                }
            setup =
                GenerateUiState.Setup(
                    document = info,
                    title = job.title,
                    category = job.category,
                    target = existing?.let(GenerateTarget::Existing) ?: GenerateTarget.NewDeck,
                    model = job.selection.model,
                    cost = ModelPricing.generationRange(size, job.selection),
                    chunks = job.chunks,
                    hasKey = hasKey,
                    decks = emptyList(),
                    provider = provider,
                    cardMix = job.cardMix,
                    termsRequired = termsRequired,
                )
            if (job.complete) return review()
            return GenerateUiState.Resume(
                info,
                deckTitle = job.deckTitle,
                existingDeck = existing != null,
                nextChunk = job.progress.nextChunk,
                chunks = job.chunks,
                cards = cards.size,
                model = job.selection.model,
                provider = provider,
                cardMix = job.cardMix,
                cost = ModelPricing.generationRange(size, job.selection, fromChunk = job.progress.nextChunk),
                hasKey = hasKey,
                termsRequired = termsRequired,
            )
        }

        /** How many chunks [doc] is split into by this version; null for a text that is too long. */
        private fun chunkCount(doc: SourceDocument): Int? =
            when (doc) {
                is SourceDocument.Pdf -> estimateGeneration(SourceSize.Pdf(doc.pageCount)).chunks
                is SourceDocument.Text -> chunkText(doc.text)?.size
            }

        private suspend fun read(uri: String): GenerateUiState {
            val result = reader.read(uri)
            val doc = (result as? SourceReadResult.Read)?.document ?: return GenerateUiState.Unusable(result.problem())
            document = doc
            val size =
                when (doc) {
                    is SourceDocument.Pdf -> {
                        SourceSize.Pdf(doc.pageCount)
                    }

                    is SourceDocument.Text -> {
                        val chunks = chunkText(doc.text) ?: return GenerateUiState.Unusable(SourceProblem.TOO_LONG)
                        SourceSize.Text(doc.text.length, chunks.size)
                    }
                }
            val provider = suspendRunCatching { aiSettings.provider.first() }.getOrDefault(AiProvider.DEFAULT)
            val model = suspendRunCatching { aiSettings.model(provider).first() }.getOrDefault(AiModelChoice.DEFAULT)
            val hasKey = suspendRunCatching { secretStore.hasApiKey(provider).first() }.getOrDefault(false)
            val choices =
                suspendRunCatching { decks.observeSummaries().first() }
                    .getOrDefault(emptyList())
                    .map { DeckChoice(it.id, it.title, it.origin) }
            return GenerateUiState
                .Setup(
                    document = DocumentInfo(doc.name, (doc as? SourceDocument.Pdf)?.pageCount, (doc as? SourceDocument.Text)?.text?.length),
                    title =
                        doc.name
                            .substringBeforeLast('.')
                            .ifBlank { doc.name }
                            .take(TextField.TITLE.maxLength),
                    category = DeckCategory.SONSTIGES,
                    target = GenerateTarget.NewDeck,
                    model = model,
                    cost = ModelPricing.generationRange(size, AiSelection(provider, model)),
                    chunks = estimateGeneration(size).chunks,
                    hasKey = hasKey,
                    decks = choices,
                    provider = provider,
                    termsRequired = termsRequired(provider),
                ).also { setup = it }
        }

        private fun updateSetup(change: (GenerateUiState.Setup) -> GenerateUiState.Setup) =
            mutableState.update { state -> (state as? GenerateUiState.Setup)?.let(change)?.also { setup = it } ?: state }

        override fun setTitle(title: String) = updateSetup { it.copy(title = title) }

        override fun setCategory(category: DeckCategory) = updateSetup { it.copy(category = category) }

        override fun setTarget(target: GenerateTarget) = updateSetup { it.copy(target = target) }

        override fun setModel(model: AiModelChoice) =
            updateSetup {
                it.copy(model = model, cost = ModelPricing.generationRange(it.document.size(it.chunks), AiSelection(it.provider, model)))
            }

        override fun setCardMix(mix: CardMix) = updateSetup { it.copy(cardMix = mix) }

        override fun start() {
            val current = state.value as? GenerateUiState.Setup ?: return
            if (!current.canStart) return
            deckId =
                when (val target = current.target) {
                    is GenerateTarget.Existing -> target.deck.id
                    GenerateTarget.NewDeck -> newDeckId(current.title.trim(), current.decks.map { it.id }.toSet())
                }
            recorder.start(newJob(current), checkNotNull(document))
            generate(firstChunk = 0)
        }

        override fun resume() {
            val resume = state.value as? GenerateUiState.Resume ?: return
            if (resume.canResume) generate(resume.nextChunk)
        }

        override fun confirmTerms() {
            viewModelScope.launch {
                suspendRunCatching { geminiConsent.confirm() }
                    .onSuccess {
                        setup = setup?.copy(termsRequired = false)
                        mutableState.update {
                            when (it) {
                                is GenerateUiState.Setup -> it.copy(termsRequired = false)
                                is GenerateUiState.Resume -> it.copy(termsRequired = false)
                                else -> it
                            }
                        }
                    }.onFailure { Timber.e(it, "Cannot store the terms confirmation") }
            }
        }

        /** Whether [provider]'s terms still need confirming: only Gemini's do; unreadable counts as not confirmed. */
        private suspend fun termsRequired(provider: AiProvider): Boolean =
            provider == AiProvider.GEMINI && !suspendRunCatching { geminiConsent.confirmed.first() }.getOrDefault(false)

        /** The job [settings] start, to be resumed later. */
        private fun newJob(settings: GenerateUiState.Setup): GenerationJob {
            val existing = (settings.target as? GenerateTarget.Existing)?.deck
            return GenerationJob(
                checkNotNull(deckId),
                settings.title.trim(),
                settings.category,
                existing?.id,
                existing?.title,
                AiSelection(settings.provider, settings.model),
                settings.cardMix,
                JobDocument(settings.document.name, settings.document.pages, settings.document.chars),
                settings.chunks,
                JobProgress(),
                clock.instant(),
            )
        }

        override fun retry() {
            val paused = state.value as? GenerateUiState.Paused ?: return
            if (cards.size >= MAX_GENERATED_CARDS) {
                limitReached = true
                mutableState.value = review()
                return
            }
            retries[paused.chunk] = retries.getOrDefault(paused.chunk, 0) + 1
            generate(paused.chunk)
        }

        private fun generate(firstChunk: Int) {
            this.firstChunk = firstChunk
            val doc = document ?: return
            val settings = setup ?: return
            val id = deckId ?: return
            val source =
                when (doc) {
                    is SourceDocument.Pdf -> GenerationSource.Pdf(doc.file, doc.pageCount)
                    is SourceDocument.Text -> GenerationSource.Text(doc.text)
                }
            val request =
                GenerationRequest(
                    source,
                    id,
                    AiSelection(settings.provider, settings.model),
                    cards,
                    firstChunk,
                    settings.cardMix,
                )
            mutableState.value = GenerateUiState.Running(firstChunk + 1, settings.chunks, cards.size, null)
            run =
                viewModelScope.launch {
                    generator.generate(request).collect(::onEvent)
                }
        }

        private fun onEvent(event: GenerationEvent) {
            when (event) {
                GenerationEvent.Uploading -> {
                    mutableState.value = GenerateUiState.Uploading
                }

                is GenerationEvent.ChunkStarted -> {
                    mutableState.value = GenerateUiState.Running(event.index + 1, event.count, cards.size, event.pages)
                }

                is GenerationEvent.ChunkDone -> {
                    progress =
                        progress.copy(
                            cards = progress.cards + event.cards,
                            rejected = progress.rejected + event.rejected,
                            duplicates = progress.duplicates + event.duplicates,
                            incomplete = if (event.incomplete) progress.incomplete + (event.index + 1) else progress.incomplete,
                        )
                    mutableState.update { if (it is GenerateUiState.Running) it.copy(cards = cards.size) else it }
                    recordProgress(event.index + 1)
                }

                is GenerationEvent.ChunkSkipped -> {
                    val pages = event.pages
                    progress =
                        if (pages == null) {
                            progress.copy(skippedSections = progress.skippedSections + 1)
                        } else {
                            progress.copy(skipped = progress.skipped + listOf(pages))
                        }
                    recordProgress(event.index + 1)
                }

                is GenerationEvent.ChunkRetrying -> {
                    val seconds = (event.wait.toMillis() + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND
                    mutableState.update { (it as? GenerateUiState.Running)?.copy(retry = AutoRetry(event.error, seconds)) ?: it }
                }

                is GenerationEvent.ChunkFailed -> {
                    mutableState.value = failure(event.error, event.index)
                }

                is GenerationEvent.Failed -> {
                    // Before the run's first chunk (e.g. the upload): a retry starts there again.
                    mutableState.value = failure(event.error, firstChunk)
                }

                is GenerationEvent.Finished -> {
                    limitReached = event.limitReached
                    // Nothing is left to generate: a resumed job goes straight to the review.
                    recordProgress(setup?.chunks ?: 0)
                    mutableState.value = review()
                }
            }
        }

        private fun failure(
            error: AiError,
            chunk: Int,
        ): GenerateUiState {
            val provider = setup?.provider ?: AiProvider.DEFAULT
            // Waiting is the remedy for a transient error, so it may always be retried; other retryable errors cost a
            // new upload each time and are limited.
            val retryable = error.transient || (error.retryable && retries.getOrDefault(chunk, 0) < MAX_RETRIES)
            return if (retryable) {
                GenerateUiState.Paused(error, chunk, cards.size, reupload = document is SourceDocument.Pdf, provider = provider)
            } else {
                GenerateUiState.Failed(error, cards.size, provider)
            }
        }

        private fun review() =
            GenerateUiState.Review(
                cards,
                cards.map { it.id }.toSet(),
                progress.rejected,
                progress.duplicates,
                progress.skipped,
                limitReached,
                skippedSections = progress.skippedSections,
                incomplete = progress.incomplete,
            )

        /** Records the progress up to [nextChunk] in the stored job. */
        private fun recordProgress(nextChunk: Int) {
            progress = progress.copy(nextChunk = nextChunk)
            recorder.record(progress)
        }

        override fun reviewSoFar() {
            run?.cancel()
            mutableState.value = if (cards.isEmpty()) GenerateUiState.Done else review()
        }

        override fun discard() {
            run?.cancel()
            recorder.end()
            mutableState.value = GenerateUiState.Done
        }

        private fun updateReview(change: (GenerateUiState.Review) -> GenerateUiState.Review) =
            mutableState.update { state ->
                (state as? GenerateUiState.Review)?.takeIf { it.save != SaveState.SAVING }?.let(change) ?: state
            }

        override fun toggle(id: CardId) = updateReview { it.copy(selected = if (id in it.selected) it.selected - id else it.selected + id) }

        override fun selectAll(selected: Boolean) =
            updateReview {
                it.copy(selected = if (selected) it.cards.map(Card::id).toSet() else emptySet())
            }

        override fun edit(
            id: CardId,
            question: String,
            answer: String,
        ) = updateReview { review ->
            review.copy(cards = review.cards.map { if (it.id == id) edited(it, question.trim(), answer.trim()) ?: it else it })
        }

        private fun edited(
            card: Card,
            question: String,
            answer: String,
        ): Card? {
            if (TextField.QUESTION.violation(question) != null) return null
            val content =
                when (val content = card.content) {
                    is QuestionAnswer -> {
                        if (TextField.ANSWER.violation(answer) != null) return null
                        QuestionAnswer(question, answer)
                    }

                    is MultipleChoice -> {
                        if (answer.isNotEmpty() && TextField.EXPLANATION.violation(answer) != null) return null
                        content.copy(question = question, explanation = answer.ifEmpty { null })
                    }
                }
            return card.copy(content = content)
        }

        override fun save() {
            val review = state.value as? GenerateUiState.Review ?: return
            if (review.save == SaveState.SAVING || review.selected.isEmpty()) return
            val settings = setup ?: return
            when (val target = settings.target) {
                // A resumed job's new deck may exist already: saved, but the app closed before the job was deleted.
                GenerateTarget.NewDeck -> {
                    confirmExisting(
                        review,
                        DeckChoice(checkNotNull(deckId), settings.title.trim(), Deck.Origin.USER),
                        newDeck = true,
                    )
                }

                is GenerateTarget.Existing -> {
                    confirmExisting(review, target.deck)
                }
            }
        }

        /** Creates an own deck from [selected]; a fresh id unless the run already chose one. */
        private suspend fun createDeck(
            title: String,
            selected: List<Card>,
            id: DeckId? = null,
        ): DeckMessage {
            val settings = checkNotNull(setup)
            val deckId =
                id ?: newDeckId(
                    title,
                    decks
                        .observeSummaries()
                        .first()
                        .map { it.id }
                        .toSet(),
                )
            val description = describer.describe(settings.document.name, LocalDate.now(clock))
            decks.create(Deck(deckId, title, description, 1, Deck.Origin.USER, selected, settings.category))
            return DeckMessage.Generated(selected.size, keepDocument(deckId))
        }

        /** Adds to [target] after a confirmation; if it does not exist, the cards become a new deck ([newDeck]: with its id). */
        private fun confirmExisting(
            review: GenerateUiState.Review,
            target: DeckChoice,
            newDeck: Boolean = false,
        ) {
            mutableState.value = review.copy(save = SaveState.SAVING)
            viewModelScope.launch {
                val stored =
                    suspendRunCatching { decks.deck(target.id) }.getOrElse {
                        mutableState.value = review.copy(save = SaveState.FAILED)
                        return@launch
                    }
                if (stored == null) {
                    // New, or deleted meanwhile (spec §2.5): the cards become a new own deck with its title.
                    mutableState.value = review
                    saving { createDeck(target.title, review.selectedCards, target.id.takeIf { newDeck }) }
                } else {
                    addingTo = target
                    val summary = extend(stored, review.selectedCards).summary
                    mutableState.value =
                        review.copy(confirmation = AddConfirmation(stored.title, summary.added, review.selected.size - summary.added))
                }
            }
        }

        override fun cancelAdd() = updateReview { it.copy(confirmation = null) }

        override fun confirmAdd() {
            val review = state.value as? GenerateUiState.Review ?: return
            if (review.confirmation == null) return
            val target = addingTo ?: return
            val selected = review.selectedCards
            saving {
                // Recomputed in the transaction: the deck may have changed since the confirmation was shown, or
                // been deleted (spec §2.5: then the cards become a new own deck).
                if (decks.update(target.id) { stored -> extend(stored, selected) } == null) {
                    createDeck(target.title, selected)
                } else {
                    DeckMessage.Generated(selected.size, keepDocument(target.id))
                }
            }
        }

        /** Keeps the document for the chat of [deckId] (its PDF copy still exists until the view model is cleared). */
        private suspend fun keepDocument(deckId: DeckId): AttachResult? = document?.let { attacher.attach(deckId, it) }

        private fun extend(
            stored: Deck,
            selected: List<Card>,
        ) = mergeDeck(
            stored,
            ImportedDeck(stored.id, stored.title, stored.description, stored.version, selected, stored.category),
            ImportStrategy.EXTEND,
        )

        private fun saving(write: suspend () -> DeckMessage) {
            updateReview { it.copy(save = SaveState.SAVING, confirmation = null) }
            viewModelScope.launch {
                suspendRunCatching { write() }.fold(
                    onSuccess = {
                        messages.post(it)
                        recorder.end()
                        mutableState.value = GenerateUiState.Done
                    },
                    onFailure = {
                        Timber.e(it, "Cannot save the generated cards")
                        mutableState.update { state -> (state as? GenerateUiState.Review)?.copy(save = SaveState.FAILED) ?: state }
                    },
                )
            }
        }

        override fun onCleared() {
            (document as? SourceDocument.Pdf)?.file?.delete()
        }
    }

/**
 * Retries of one chunk after an error that is not transient before a pause becomes a failure (each retry of a PDF
 * uploads and caches it again).
 */
private const val MAX_RETRIES = 3

private const val MILLIS_PER_SECOND = 1_000L

/** The route argument that opens the stored job instead of a picked document. */
const val RESUME_JOB_URI = "dlrg-job:resume"

/** The size [estimateGeneration] needs: a PDF's pages, or a text's characters in [chunks]. */
private fun DocumentInfo.size(chunks: Int): SourceSize = pages?.let(SourceSize::Pdf) ?: SourceSize.Text(chars ?: 0, chunks)
