package de.vikueb.dlrglernen.data.bundled

import dagger.Lazy
import de.vikueb.dlrglernen.data.di.ApplicationScope
import de.vikueb.dlrglernen.domain.bundled.BundledDeckSyncReport
import de.vikueb.dlrglernen.domain.bundled.SyncBundledDecks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/**
 * Runs [SyncBundledDecks] once per process in [scope] and publishes the outcome. Nothing escapes: a failure ends
 * in [State.Failed] (logged in debug builds). The sync is resolved lazily inside [scope], so creating this object
 * (e.g. in `Application.onCreate`) does not open the database.
 */
@Singleton
class BundledDeckSync
    @Inject
    constructor(
        private val sync: Lazy<SyncBundledDecks>,
        @param:ApplicationScope private val scope: CoroutineScope,
    ) {
        sealed interface State {
            data object Running : State

            data class Done(
                val report: BundledDeckSyncReport,
            ) : State

            data class Failed(
                val cause: Exception,
            ) : State
        }

        private val started = AtomicBoolean(false)
        private val mutableState = MutableStateFlow<State>(State.Running)
        val state: StateFlow<State> = mutableState.asStateFlow()

        fun start() {
            if (!started.compareAndSet(false, true)) return
            scope.launch {
                mutableState.value =
                    try {
                        State.Done(sync.get()()).also { report(it.report) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Timber.e(e, "Bundled deck sync failed")
                        State.Failed(e)
                    }
            }
        }

        private fun report(report: BundledDeckSyncReport) {
            report.invalidFiles.forEach { Timber.w("Skipped invalid bundled deck file %s", it) }
            report.failed.forEach { Timber.w("Bundled deck %s failed to sync", it.value) }
        }
    }
