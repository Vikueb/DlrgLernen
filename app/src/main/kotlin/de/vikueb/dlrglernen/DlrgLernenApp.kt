package de.vikueb.dlrglernen

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import de.vikueb.dlrglernen.data.bundled.BundledDeckSync
import de.vikueb.dlrglernen.ui.importing.StartupCleanup
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class DlrgLernenApp : Application() {
    @Inject
    lateinit var bundledDeckSync: BundledDeckSync

    @Inject
    lateinit var startupCleanup: StartupCleanup

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) Timber.plant(Timber.DebugTree())
        bundledDeckSync.start()
        startupCleanup.start()
    }
}
