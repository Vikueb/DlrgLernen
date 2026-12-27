package de.vikueb.dlrglernen.data.di

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.storage.StorageManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.data.ondevice.DefaultOnDeviceModels
import de.vikueb.dlrglernen.data.ondevice.ModelInstaller
import de.vikueb.dlrglernen.data.ondevice.SystemModelDownloads
import de.vikueb.dlrglernen.data.ondevice.allocatableBytes
import de.vikueb.dlrglernen.data.ondevice.deviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModels
import kotlinx.coroutines.Dispatchers
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object OnDeviceModule {
    /** The model lives in internal storage that is not backed up (gigabytes, downloadable again). */
    @Provides
    @Singleton
    fun onDeviceModels(
        @ApplicationContext context: Context,
        @AiPreferences preferences: DataStore<Preferences>,
    ): OnDeviceModels {
        val storage = context.getSystemService(StorageManager::class.java)
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(memory)
        return DefaultOnDeviceModels(
            suited = deviceModel(memory.totalMem, Build.SUPPORTED_ABIS.toList()),
            downloads = SystemModelDownloads(context),
            installer = ModelInstaller(File(context.noBackupFilesDir, "models")),
            preferences = preferences,
            freeBytes = { storage.allocatableBytes(context.noBackupFilesDir) },
            io = Dispatchers.IO,
        )
    }
}
