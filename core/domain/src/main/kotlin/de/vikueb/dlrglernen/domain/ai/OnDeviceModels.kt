package de.vikueb.dlrglernen.domain.ai

import kotlinx.coroutines.flow.Flow
import java.io.File

/**
 * The on-device model of this phone (docs/design/phase9-on-device.md §3): which one suits it, its download and the
 * verified file. At most one model is installed.
 */
interface OnDeviceModels {
    /** The largest model this device can run ([OnDeviceModel.forDevice]), or null if none. */
    val suited: OnDeviceModel?

    val state: Flow<OnDeviceModelState>

    /** The installed model's file, checked against its [OnDeviceModel.sha256] when it was installed; null if none. */
    suspend fun installedFile(): File?

    /** Downloads [model] (replacing an installed one only once it is verified); [wifiOnly] waits for Wi-Fi. */
    suspend fun download(
        model: OnDeviceModel,
        wifiOnly: Boolean,
    )

    /** Stops a running download and removes what it fetched. */
    suspend fun cancel()

    /** Removes the installed model. */
    suspend fun delete()
}

/** Where the on-device model stands. */
sealed interface OnDeviceModelState {
    /** The device cannot run any model ([OnDeviceModels.suited] is null). */
    data object Unsupported : OnDeviceModelState

    /** No model is installed; [model] is the one to offer. */
    data class Absent(
        val model: OnDeviceModel,
    ) : OnDeviceModelState

    /** [model] is being fetched: [bytes] of [OnDeviceModel.bytes]; [waiting] while it waits for a network (Wi-Fi if so chosen). */
    data class Downloading(
        val model: OnDeviceModel,
        val bytes: Long,
        val waiting: Boolean = false,
    ) : OnDeviceModelState

    /** The download of [model] is complete and its checksum is being checked. */
    data class Verifying(
        val model: OnDeviceModel,
    ) : OnDeviceModelState

    data class Installed(
        val model: OnDeviceModel,
    ) : OnDeviceModelState

    /** The download of [model] failed for [reason]; nothing of it is kept. */
    data class Failed(
        val model: OnDeviceModel,
        val reason: DownloadFailure,
    ) : OnDeviceModelState
}

enum class DownloadFailure {
    /** Not enough free storage. */
    NO_SPACE,

    /** The connection failed or the server refused. */
    NETWORK,

    /** The file does not match its checksum: damaged or not the expected file. */
    CHECKSUM,
}
