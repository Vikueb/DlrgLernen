package de.vikueb.dlrglernen.data.ondevice

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.settings.DataStoreAiSettings
import de.vikueb.dlrglernen.domain.ai.DownloadFailure
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel.E2B
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel.E4B
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class DefaultOnDeviceModelsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val downloads = FakeDownloads()
    private val installer get() = ModelInstaller(File(folder.root, "models"))

    private class FakeDownloads : ModelDownloads {
        val enqueued = mutableListOf<Triple<Long, OnDeviceModel, Boolean>>()
        val removed = mutableListOf<Long>()
        val statuses = mutableMapOf<Long, DownloadStatus>()

        override fun enqueue(
            model: OnDeviceModel,
            wifiOnly: Boolean,
        ): Long = (enqueued.size + 1L).also { enqueued += Triple(it, model, wifiOnly) }

        override fun status(id: Long) = statuses[id]

        override fun remove(id: Long) {
            removed += id
        }
    }

    private fun TestScope.models(
        suited: OnDeviceModel? = E4B,
        free: Long = Long.MAX_VALUE,
        checksum: (OnDeviceModel) -> String = OnDeviceModel::sha256,
    ) = DefaultOnDeviceModels(
        suited = suited,
        downloads = downloads,
        installer = installer,
        preferences = DataStoreAiSettings.preferences(backgroundScope) { File(folder.root, "ai.preferences_pb") },
        freeBytes = { free },
        io = StandardTestDispatcher(testScheduler),
        checksum = checksum,
    )

    private fun sha256(text: String) =
        MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") {
            "%02x".format(it)
        }

    @Test
    fun offersTheSuitedModel() =
        runTest {
            assertThat(models().state.first()).isEqualTo(OnDeviceModelState.Absent(E4B))
        }

    @Test
    fun offersNoneOnAnUnsuitedDevice() =
        runTest {
            assertThat(models(suited = null).state.first()).isEqualTo(OnDeviceModelState.Unsupported)
        }

    @Test
    fun downloadsVerifiesAndInstalls() =
        runTest {
            val models = models(checksum = { sha256("modell") })
            models.download(E4B, wifiOnly = true)
            assertThat(downloads.enqueued.single()).isEqualTo(Triple(1L, E4B, true))

            models.state.test {
                downloads.statuses[1] = DownloadStatus.Running(bytes = 0, waitingForWifi = true)
                assertThat(awaitItem()).isEqualTo(OnDeviceModelState.Downloading(E4B, 0, waitingForWifi = true))
                downloads.statuses[1] = DownloadStatus.Running(bytes = 1_000)
                assertThat(awaitItem()).isEqualTo(OnDeviceModelState.Downloading(E4B, 1_000))
                downloads.statuses[1] = DownloadStatus.Done(folder.newFile().apply { writeText("modell") })
                assertThat(awaitItem()).isEqualTo(OnDeviceModelState.Verifying(E4B))
                assertThat(awaitItem()).isEqualTo(OnDeviceModelState.Installed(E4B))
            }
            assertThat(downloads.removed).containsExactly(1L)
            assertThat(models.installedFile()).isEqualTo(File(folder.root, "models/${E4B.fileName}"))
        }

    @Test
    fun aDamagedDownloadFailsAndCanBeRetried() =
        runTest {
            val models = models(checksum = { sha256("modell") })
            models.download(E2B, wifiOnly = false)
            downloads.statuses[1] = DownloadStatus.Done(folder.newFile().apply { writeText("kaputt") })

            models.state.test {
                assertThat(awaitItem()).isEqualTo(OnDeviceModelState.Verifying(E2B))
                assertThat(awaitItem()).isEqualTo(OnDeviceModelState.Failed(E2B, DownloadFailure.CHECKSUM))
                models.download(E2B, wifiOnly = false)
                downloads.statuses[2] = DownloadStatus.Running(bytes = 5)
                assertThat(awaitItem()).isEqualTo(OnDeviceModelState.Downloading(E2B, 5))
            }
            assertThat(models.installedFile()).isNull()
        }

    @Test
    fun aFailedOrVanishedDownloadIsReported() =
        runTest {
            val models = models()
            models.download(E4B, wifiOnly = false)
            downloads.statuses[1] = DownloadStatus.Failed(DownloadFailure.NO_SPACE)
            assertThat(models.state.first()).isEqualTo(OnDeviceModelState.Failed(E4B, DownloadFailure.NO_SPACE))

            models.download(E4B, wifiOnly = false)
            assertThat(models.state.first()).isEqualTo(OnDeviceModelState.Failed(E4B, DownloadFailure.NETWORK))
        }

    @Test
    fun tooLittleSpaceStartsNoDownload() =
        runTest {
            val models = models(free = E2B.bytes)

            models.download(E2B, wifiOnly = false)

            assertThat(downloads.enqueued).isEmpty()
            assertThat(models.state.first()).isEqualTo(OnDeviceModelState.Failed(E2B, DownloadFailure.NO_SPACE))
        }

    @Test
    fun cancellingRemovesTheDownload() =
        runTest {
            val models = models()
            models.download(E4B, wifiOnly = false)

            models.cancel()

            assertThat(downloads.removed).containsExactly(1L)
            assertThat(models.state.first()).isEqualTo(OnDeviceModelState.Absent(E4B))
        }

    @Test
    fun aNewDownloadReplacesARunningOne() =
        runTest {
            val models = models()
            models.download(E4B, wifiOnly = false)

            models.download(E2B, wifiOnly = false)

            assertThat(downloads.removed).containsExactly(1L)
            assertThat(downloads.enqueued.last()).isEqualTo(Triple(2L, E2B, false))
        }

    @Test
    fun deletingRemovesTheModel() =
        runTest {
            val models = models(checksum = { sha256("modell") })
            installer.install(folder.newFile().apply { writeText("modell") }, E4B.fileName, sha256("modell"))

            models.state.test {
                assertThat(awaitItem()).isEqualTo(OnDeviceModelState.Installed(E4B))
                models.delete()
                assertThat(awaitItem()).isEqualTo(OnDeviceModelState.Absent(E4B))
            }
            assertThat(models.installedFile()).isNull()
        }
}
