package de.vikueb.dlrglernen.data.ondevice

import de.vikueb.dlrglernen.domain.ai.DownloadFailure
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import java.io.File

/** Fetches model files in the background, also while the app is closed (the system's download service). */
internal interface ModelDownloads {
    /** Starts fetching [model]'s file; [wifiOnly] waits for an unmetered network. Returns the download's id. */
    fun enqueue(
        model: OnDeviceModel,
        wifiOnly: Boolean,
    ): Long

    /** Where download [id] stands, or null if it is unknown (e.g. removed by the user in the system). */
    fun status(id: Long): DownloadStatus?

    /** Stops download [id] and deletes its file. */
    fun remove(id: Long)
}

internal sealed interface DownloadStatus {
    data class Running(
        val bytes: Long,
        val waitingForWifi: Boolean = false,
    ) : DownloadStatus

    data class Done(
        val file: File,
    ) : DownloadStatus

    data class Failed(
        val reason: DownloadFailure,
    ) : DownloadStatus
}
