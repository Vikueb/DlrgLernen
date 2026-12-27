package de.vikueb.dlrglernen.data.ondevice

import android.app.DownloadManager
import android.content.Context
import android.database.Cursor
import androidx.core.net.toUri
import de.vikueb.dlrglernen.domain.ai.DownloadFailure
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import java.io.File

/**
 * [ModelDownloads] with the system's [DownloadManager]: it resumes after a lost connection, keeps going while the app
 * is closed and shows its progress as a notification. Files go to the app's own external folder (no permission);
 * [ModelInstaller] verifies and moves them into internal storage.
 */
internal class SystemModelDownloads(
    private val context: Context,
) : ModelDownloads {
    private val manager = checkNotNull(context.getSystemService(DownloadManager::class.java))

    override fun enqueue(
        model: OnDeviceModel,
        wifiOnly: Boolean,
    ): Long {
        // A leftover would make the system pick another file name.
        context.getExternalFilesDir(DIR)?.let { File(it, model.fileName).delete() }
        val request =
            DownloadManager
                .Request(model.url.toUri())
                .setTitle(model.displayName)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(context, DIR, model.fileName)
                .setAllowedOverMetered(!wifiOnly)
                .setAllowedOverRoaming(!wifiOnly)
        @Suppress("DEPRECATION") // Hides the file from the Downloads app on Android 9 and older; ignored later.
        request.setVisibleInDownloadsUi(false)
        return manager.enqueue(request)
    }

    override fun status(id: Long): DownloadStatus? =
        manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
            if (!cursor.moveToFirst()) return null
            when (cursor.int(DownloadManager.COLUMN_STATUS)) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    cursor
                        .string(DownloadManager.COLUMN_LOCAL_URI)
                        ?.toUri()
                        ?.path
                        ?.let { DownloadStatus.Done(File(it)) }
                        ?: DownloadStatus.Failed(DownloadFailure.NETWORK)
                }

                DownloadManager.STATUS_FAILED -> {
                    DownloadStatus.Failed(failure(cursor.int(DownloadManager.COLUMN_REASON)))
                }

                else -> {
                    DownloadStatus.Running(
                        bytes = cursor.long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR),
                        // Pending: not started, e.g. a Wi-Fi-only download without Wi-Fi; paused: lost its network.
                        waiting = cursor.int(DownloadManager.COLUMN_STATUS) != DownloadManager.STATUS_RUNNING,
                    )
                }
            }
        }

    override fun remove(id: Long) {
        manager.remove(id)
    }

    private fun failure(reason: Int) =
        when (reason) {
            DownloadManager.ERROR_INSUFFICIENT_SPACE, DownloadManager.ERROR_DEVICE_NOT_FOUND -> DownloadFailure.NO_SPACE
            else -> DownloadFailure.NETWORK
        }

    private fun Cursor.int(column: String) = getColumnIndex(column).takeIf { it >= 0 }?.let(::getInt) ?: 0

    private fun Cursor.long(column: String) = getColumnIndex(column).takeIf { it >= 0 }?.let(::getLong) ?: 0L

    private fun Cursor.string(column: String) = getColumnIndex(column).takeIf { it >= 0 }?.let(::getString)

    private companion object {
        const val DIR = "models"
    }
}
