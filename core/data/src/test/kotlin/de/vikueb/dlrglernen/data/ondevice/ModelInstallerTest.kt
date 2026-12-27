package de.vikueb.dlrglernen.data.ondevice

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.DownloadFailure
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class ModelInstallerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dir get() = File(folder.root, "models")
    private val installer get() = ModelInstaller(dir)

    private fun download(text: String) = folder.newFile().apply { writeText(text) }

    private fun sha256(text: String) =
        MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).joinToString("") {
            "%02x".format(it)
        }

    @Test
    fun aMatchingDownloadIsMovedInAndReplacesTheOtherModel() {
        installer.install(download("alt"), OnDeviceModel.E4B.fileName, sha256("alt"))

        val source = download("modell")
        assertThat(installer.install(source, OnDeviceModel.E2B.fileName, sha256("modell"))).isNull()

        assertThat(source.exists()).isFalse()
        assertThat(installer.installed()).isEqualTo(OnDeviceModel.E2B to File(dir, OnDeviceModel.E2B.fileName))
        assertThat(File(dir, OnDeviceModel.E2B.fileName).readText()).isEqualTo("modell")
        assertThat(dir.list()).asList().containsExactly(OnDeviceModel.E2B.fileName)
    }

    @Test
    fun aDamagedDownloadIsDiscardedAndKeepsTheInstalledModel() {
        installer.install(download("alt"), OnDeviceModel.E4B.fileName, sha256("alt"))

        val source = download("kaputt")
        assertThat(installer.install(source, OnDeviceModel.E2B.fileName, sha256("modell"))).isEqualTo(DownloadFailure.CHECKSUM)

        assertThat(source.exists()).isFalse()
        assertThat(installer.installed()?.first).isEqualTo(OnDeviceModel.E4B)
        assertThat(dir.list()).asList().containsExactly(OnDeviceModel.E4B.fileName)
    }

    @Test
    fun aMissingDownloadIsANetworkFailure() {
        assertThat(installer.install(File(folder.root, "weg"), OnDeviceModel.E2B.fileName, sha256("x"))).isEqualTo(DownloadFailure.NETWORK)
        assertThat(installer.installed()).isNull()
    }

    @Test
    fun deletesTheInstalledModel() {
        installer.install(download("alt"), OnDeviceModel.E4B.fileName, sha256("alt"))

        installer.delete()

        assertThat(installer.installed()).isNull()
    }

    @Test
    fun leftoversOfAnInterruptedInstallAreNoModel() {
        dir.mkdirs()
        File(dir, OnDeviceModel.E4B.fileName + ".part").writeText("halb")

        assertThat(installer.installed()).isNull()
        installer.delete()
        assertThat(dir.list()).asList().isEmpty()
    }
}
