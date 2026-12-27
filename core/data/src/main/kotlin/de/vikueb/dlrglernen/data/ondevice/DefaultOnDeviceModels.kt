package de.vikueb.dlrglernen.data.ondevice

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import de.vikueb.dlrglernen.domain.ai.DownloadFailure
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.domain.ai.OnDeviceModels
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * [OnDeviceModels] with the system's [downloads] and the [installer]'s verified copy. The running download and the
 * last failure are kept in [preferences], so a download that finished while the app was closed is verified the next
 * time the [state] is watched (polled every [poll] while a download runs). A download needs twice the model's size
 * of [freeBytes]: the download and the verified copy exist side by side for a moment.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class DefaultOnDeviceModels(
    override val suited: OnDeviceModel?,
    private val downloads: ModelDownloads,
    private val installer: ModelInstaller,
    private val preferences: DataStore<Preferences>,
    private val freeBytes: () -> Long,
    private val io: CoroutineDispatcher,
    private val poll: Duration = 1.seconds,
    private val checksum: (OnDeviceModel) -> String = OnDeviceModel::sha256,
) : OnDeviceModels {
    private val mutex = Mutex()

    /** Changes of the installed file, which [preferences] do not show. */
    private val installs = MutableStateFlow(0)

    override val state: Flow<OnDeviceModelState> =
        combine(preferences.data, installs) { preferences, _ -> preferences.record() }
            .flatMapLatest { record -> record.download?.let { watch(it) } ?: flow { emit(idle(record.failure)) } }
            .distinctUntilChanged()
            .flowOn(io)

    override suspend fun installedFile(): File? = withContext(io) { installer.installed()?.second }

    override suspend fun download(
        model: OnDeviceModel,
        wifiOnly: Boolean,
    ): Unit =
        mutex.withLock {
            val running =
                preferences.data
                    .first()
                    .record()
                    .download
            running?.let { downloads.remove(it.id) }
            if (withContext(io) { freeBytes() } < 2 * model.bytes) {
                preferences.edit { it.store(download = null, failure = model to DownloadFailure.NO_SPACE) }
            } else {
                val id = withContext(io) { downloads.enqueue(model, wifiOnly) }
                preferences.edit { it.store(download = Download(id, model), failure = null) }
            }
        }

    override suspend fun cancel(): Unit =
        mutex.withLock {
            preferences.data
                .first()
                .record()
                .download
                ?.let { downloads.remove(it.id) }
            preferences.edit { it.store(download = null, failure = null) }
        }

    override suspend fun delete(): Unit =
        mutex.withLock {
            withContext(io) { installer.delete() }
            preferences.edit { it.store(download = null, failure = null) }
            installs.value++
        }

    private fun idle(failure: Pair<OnDeviceModel, DownloadFailure>?): OnDeviceModelState =
        failure?.let { (model, reason) -> OnDeviceModelState.Failed(model, reason) }
            ?: installer.installed()?.let { OnDeviceModelState.Installed(it.first) }
            ?: suited?.let { OnDeviceModelState.Absent(it) }
            ?: OnDeviceModelState.Unsupported

    private fun watch(download: Download): Flow<OnDeviceModelState> =
        flow {
            while (true) {
                when (val status = downloads.status(download.id)) {
                    is DownloadStatus.Running -> {
                        emit(OnDeviceModelState.Downloading(download.model, status.bytes, status.waitingForWifi))
                    }

                    is DownloadStatus.Done -> {
                        emit(OnDeviceModelState.Verifying(download.model))
                        return@flow finish(download) { installer.install(status.file, download.model.fileName, checksum(download.model)) }
                    }

                    is DownloadStatus.Failed -> {
                        return@flow finish(download) { status.reason }
                    }

                    null -> {
                        return@flow finish(download) { DownloadFailure.NETWORK }
                    }
                }
                delay(poll)
            }
        }

    /** Ends [download] with the outcome of [result] (null: installed), unless it was cancelled or replaced meanwhile. */
    private suspend fun finish(
        download: Download,
        result: () -> DownloadFailure?,
    ): Unit =
        mutex.withLock {
            if (preferences.data
                    .first()
                    .record()
                    .download != download
            ) {
                return@withLock
            }
            val failure = result()
            downloads.remove(download.id)
            preferences.edit { it.store(download = null, failure = failure?.let { download.model to it }) }
            installs.value++
        }

    private data class Download(
        val id: Long,
        val model: OnDeviceModel,
    )

    private data class Record(
        val download: Download?,
        val failure: Pair<OnDeviceModel, DownloadFailure>?,
    )

    private fun Preferences.record(): Record {
        val model = OnDeviceModel.fromStored(this[MODEL])
        val id = this[DOWNLOAD_ID]
        val failure = this[FAILURE]?.let { stored -> DownloadFailure.entries.firstOrNull { it.name == stored } }
        return Record(
            download = if (model != null && id != null) Download(id, model) else null,
            failure = if (model != null && failure != null) model to failure else null,
        )
    }

    private fun MutablePreferences.store(
        download: Download?,
        failure: Pair<OnDeviceModel, DownloadFailure>?,
    ) {
        val model = download?.model ?: failure?.first
        if (model == null) remove(MODEL) else this[MODEL] = model.name
        if (download == null) remove(DOWNLOAD_ID) else this[DOWNLOAD_ID] = download.id
        if (failure == null) remove(FAILURE) else this[FAILURE] = failure.second.name
    }

    private companion object {
        val MODEL = stringPreferencesKey("on_device_model")
        val DOWNLOAD_ID = longPreferencesKey("on_device_download_id")
        val FAILURE = stringPreferencesKey("on_device_failure")
    }
}
