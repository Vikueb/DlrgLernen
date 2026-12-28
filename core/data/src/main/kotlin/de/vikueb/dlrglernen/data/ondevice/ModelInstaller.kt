package de.vikueb.dlrglernen.data.ondevice

import de.vikueb.dlrglernen.domain.ai.DownloadFailure
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.DigestOutputStream
import java.security.MessageDigest

/**
 * The installed on-device model in [dir] (app-internal, not backed up): a downloaded file is copied in while its
 * SHA-256 is computed, and only a matching copy gets the model's file name, so whatever has that name was verified.
 * The download itself (in storage other apps may reach on old Android versions) is never loaded. At most one model
 * is kept. Blocking: run off the main thread.
 */
internal class ModelInstaller(
    private val dir: File,
) {
    fun installed(): Pair<OnDeviceModel, File>? =
        OnDeviceModel.entries.firstNotNullOfOrNull { model -> File(dir, model.fileName).takeIf { it.isFile }?.let { model to it } }

    /** Installs [source] as [fileName] if it matches [sha256], else returns why not; [source] is deleted either way. */
    fun install(
        source: File,
        fileName: String,
        sha256: String,
    ): DownloadFailure? {
        dir.mkdirs()
        val part = File(dir, "$fileName.part")
        return try {
            if (copyHashing(source, part) != sha256) {
                DownloadFailure.CHECKSUM
            } else {
                dir.listFiles()?.filter { it != part }?.forEach { it.delete() }
                if (part.renameTo(File(dir, fileName))) null else DownloadFailure.NO_SPACE
            }
        } catch (_: FileNotFoundException) {
            DownloadFailure.NETWORK
        } catch (_: IOException) {
            // A local copy fails for want of space in practice.
            DownloadFailure.NO_SPACE
        } finally {
            part.delete()
            source.delete()
        }
    }

    fun delete() {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun copyHashing(
        source: File,
        target: File,
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        source.inputStream().use { input -> DigestOutputStream(target.outputStream(), digest).use { input.copyTo(it, BUFFER) } }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val BUFFER = 1 shl 20
    }
}
