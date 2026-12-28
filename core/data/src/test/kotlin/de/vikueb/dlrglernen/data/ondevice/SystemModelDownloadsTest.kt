package de.vikueb.dlrglernen.data.ondevice

import android.app.DownloadManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.DownloadFailure
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDownloadManager
import java.io.File

@RunWith(RobolectricTestRunner::class)
class SystemModelDownloadsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(DownloadManager::class.java)
    private val downloads = SystemModelDownloads(context)

    private fun request(id: Long) = shadowOf(shadowOf(manager).getRequest(id))

    @Test
    fun fetchesThePinnedFileIntoTheAppsOwnFolderWithANotification() {
        val id = downloads.enqueue(OnDeviceModel.E4B, wifiOnly = true)

        val request = request(id)
        assertThat(request.uri.toString()).isEqualTo(OnDeviceModel.E4B.url)
        assertThat(request.destination.path).isEqualTo(File(context.getExternalFilesDir("models"), OnDeviceModel.E4B.fileName).path)
        assertThat(request.title.toString()).isEqualTo("Gemma 4 E4B")
        assertThat(request.notificationVisibility).isEqualTo(DownloadManager.Request.VISIBILITY_VISIBLE)
        assertThat(request.allowedOverMetered).isFalse()
        assertThat(request.allowedOverRoaming).isFalse()
        assertThat(request.visibleInDownloadsUi).isFalse()
    }

    @Test
    fun anyNetworkIfAllowed() {
        val request = request(downloads.enqueue(OnDeviceModel.E2B, wifiOnly = false))

        assertThat(request.allowedOverMetered).isTrue()
    }

    @Test
    fun reportsProgressCompletionAndFailure() {
        val id = downloads.enqueue(OnDeviceModel.E2B, wifiOnly = false)
        val request = request(id)

        request.status = DownloadManager.STATUS_RUNNING
        request.bytesSoFar = 1_234
        assertThat(downloads.status(id)).isEqualTo(DownloadStatus.Running(1_234))

        request.status = DownloadManager.STATUS_SUCCESSFUL
        assertThat(downloads.status(id)).isEqualTo(DownloadStatus.Done(File(request.destination.path!!)))

        request.status = DownloadManager.STATUS_FAILED
        assertThat(downloads.status(id)).isEqualTo(DownloadStatus.Failed(DownloadFailure.NETWORK))
    }

    @Test
    fun aPendingOrPausedDownloadWaitsForAConnection() {
        val id = downloads.enqueue(OnDeviceModel.E4B, wifiOnly = true)
        val request = request(id)

        // Without Wi-Fi, a Wi-Fi-only download stays pending: the system does not start it.
        request.status = DownloadManager.STATUS_PENDING
        assertThat(downloads.status(id)).isEqualTo(DownloadStatus.Running(0, waiting = true))

        request.status = DownloadManager.STATUS_PAUSED
        request.bytesSoFar = 500
        assertThat(downloads.status(id)).isEqualTo(DownloadStatus.Running(500, waiting = true))
    }

    @Test
    fun anUnknownOrRemovedDownloadHasNoStatus() {
        val id = downloads.enqueue(OnDeviceModel.E2B, wifiOnly = false)

        downloads.remove(id)

        assertThat(downloads.status(id)).isNull()
        assertThat(downloads.status(99)).isNull()
        ShadowDownloadManager.reset()
    }
}
