package de.vikueb.dlrglernen.ui.generate

import de.vikueb.dlrglernen.domain.generation.GenerationJob
import de.vikueb.dlrglernen.domain.generation.GenerationJobStore
import de.vikueb.dlrglernen.domain.generation.JobProgress
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import de.vikueb.dlrglernen.ui.importing.SourceDocument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Writes a run's resumable job (F.13) in [scope]: storing it, recording its progress, deleting it. The writes run in
 * the order they were asked for and to their end, even when the run is cancelled or the screen closes, so a discard
 * waits for a job that is still being stored (and encrypted). The run never waits for them; a failed write is
 * logged, and the run goes on without being resumable.
 */
internal class JobRecorder(
    private val jobs: GenerationJobStore,
    private val files: JobDocumentFiles,
    private val scope: CoroutineScope,
) {
    private val writes = Mutex()

    /** A job was stored (or is being stored) or restored, and not deleted yet. */
    private var active = false

    /** Stores [job] with [document], replacing any other job. */
    fun start(
        job: GenerationJob,
        document: SourceDocument,
    ) {
        active = true
        write("store") { jobs.start(job) { files.write(document, it) } }
    }

    /** The run continues the job that is already stored. */
    fun restored() {
        active = true
    }

    fun record(progress: JobProgress) {
        if (active) write("record") { jobs.record(progress) }
    }

    /** Deletes the job: its cards were saved or discarded. */
    fun end() {
        if (!active) return
        active = false
        write("delete") { jobs.discard() }
    }

    private fun write(
        what: String,
        block: suspend () -> Unit,
    ) {
        scope.launch {
            withContext(NonCancellable) {
                writes.withLock { suspendRunCatching { block() }.onFailure { Timber.e(it, "Cannot %s the generation job", what) } }
            }
        }
    }
}
