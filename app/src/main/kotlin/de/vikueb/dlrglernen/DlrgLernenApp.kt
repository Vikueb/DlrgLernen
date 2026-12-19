package de.vikueb.dlrglernen

import android.app.Application
import android.util.Log
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import de.vikueb.dlrglernen.domain.bundled.SyncBundledDecks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class DlrgLernenApp : Application() {
    /** Lazy: opening the database and the Keystore key happens off the main thread. */
    @Inject
    lateinit var syncBundledDecks: Lazy<SyncBundledDecks>

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            val report = syncBundledDecks.get()()
            report.invalidFiles.forEach { Log.w(TAG, "Skipped invalid bundled deck file $it") }
        }
    }

    private companion object {
        const val TAG = "DlrgLernenApp"
    }
}
