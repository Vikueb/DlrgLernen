package de.vikueb.dlrglernen.ui.decks

import android.content.Context
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import de.vikueb.dlrglernen.di.DefaultDispatcher
import de.vikueb.dlrglernen.di.IoDispatcher
import de.vikueb.dlrglernen.domain.format.DeckEncodeResult
import de.vikueb.dlrglernen.domain.format.DeckFormat
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

enum class ExportResult { Exported, TooLarge, Failed }

/** Writes a deck as a deck file to a document the user created with the Storage Access Framework (5.5b). */
fun interface DeckExporter {
    /** Exports the stored deck [id] to [uri] (untrusted: only `content://` is written). */
    suspend fun export(
        id: DeckId,
        uri: String,
    ): ExportResult
}

/**
 * Exports what [DeckFormat.encode] writes: the deck's metadata and active cards, never archived cards, progress,
 * chats or whether the deck is bundled. The file is truncated first (`wt`), so an overwritten longer file leaves no
 * remains.
 */
class ContentDeckExporter
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val decks: DeckRepository,
        private val format: DeckFormat,
        @param:IoDispatcher private val io: CoroutineDispatcher,
        @param:DefaultDispatcher private val default: CoroutineDispatcher,
    ) : DeckExporter {
        override suspend fun export(
            id: DeckId,
            uri: String,
        ): ExportResult =
            // Not cancellable: the user already created the document, leaving the screen must not leave it empty.
            withContext(NonCancellable) { write(id, uri) }

        private suspend fun write(
            id: DeckId,
            uri: String,
        ): ExportResult {
            val target = uri.toUri()
            if (target.scheme != CONTENT_SCHEME) return ExportResult.Failed
            val encoded =
                suspendRunCatching { decks.deck(id) }.getOrNull()?.let { withContext(default) { format.encode(it) } }
                    ?: return ExportResult.Failed
            val json = (encoded as? DeckEncodeResult.Success)?.json ?: return ExportResult.TooLarge
            return withContext(io) {
                suspendRunCatching {
                    checkNotNull(context.contentResolver.openOutputStream(target, "wt")) { "no output stream" }.use {
                        it.write(json.toByteArray(Charsets.UTF_8))
                    }
                }.fold(
                    onSuccess = { ExportResult.Exported },
                    onFailure = {
                        Timber.w(it, "Cannot write the exported deck")
                        ExportResult.Failed
                    },
                )
            }
        }

        private companion object {
            const val CONTENT_SCHEME = "content"
        }
    }
