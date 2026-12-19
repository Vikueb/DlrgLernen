package de.vikueb.dlrglernen

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import de.vikueb.dlrglernen.data.bundled.BundledDeckSync
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class DlrgLernenApp : Application() {
    @Inject
    lateinit var bundledDeckSync: BundledDeckSync

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) Timber.plant(Timber.DebugTree())
        bundledDeckSync.start()
    }
}
