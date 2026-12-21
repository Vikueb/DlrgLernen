package de.vikueb.dlrglernen.ui.importing

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.generation.SourceLimits
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
class ContentSourceReaderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val uri = "content://test.documents/document/1"
    private val limits = SourceLimits(maxPdfBytes = 1_000, maxPdfPages = 10, maxTextBytes = 100)
    private var pages: (File) -> Int = { 3 }
    private val counted = mutableListOf<File>()

    private fun serve(bytes: ByteArray) = serve(ByteArrayInputStream(bytes))

    private fun serve(stream: InputStream) = shadowOf(context.contentResolver).registerInputStream(Uri.parse(uri), stream)

    private fun read(target: String = uri): SourceReadResult {
        var result: SourceReadResult? = null
        runTest {
            val reader =
                ContentSourceReader(context, StandardTestDispatcher(testScheduler), limits) { file ->
                    counted += file
                    pages(file)
                }
            result = reader.read(target)
        }
        return checkNotNull(result)
    }

    private fun pdf(size: Int = 200) = "%PDF-1.7\n".toByteArray() + ByteArray(size - 9) { 'x'.code.toByte() }

    @Test
    fun aPdfIsRecognisedByItsContentCopiedPrivatelyAndCounted() {
        val bytes = pdf()
        serve(bytes)

        val result = read() as SourceReadResult.Read
        val document = result.document as SourceDocument.Pdf

        assertThat(document.pageCount).isEqualTo(3)
        assertThat(document.file.readBytes()).isEqualTo(bytes)
        assertThat(document.file.parentFile).isEqualTo(File(context.cacheDir, "import"))
        assertThat(counted).containsExactly(document.file)
    }

    @Test
    fun aTooLargePdfIsRejectedWithoutReadingItAllAndLeavesNoCopy() {
        val stream = CountingStream(pdf(5_000))
        serve(stream)

        assertThat(read()).isEqualTo(SourceReadResult.TooLarge)
        assertThat(stream.read).isAtMost(limits.maxPdfBytes + 1 + BUFFER)
        assertThat(importDir().listFiles().orEmpty()).isEmpty()
    }

    @Test
    fun tooManyPagesEncryptionAndDamageAreReportedWithoutACopy() {
        serve(pdf())
        pages = { 11 }
        assertThat(read()).isEqualTo(SourceReadResult.TooManyPages)

        serve(pdf())
        pages = { throw SecurityException("password") }
        assertThat(read()).isEqualTo(SourceReadResult.Encrypted)

        serve(pdf())
        pages = { throw IOException("damaged") }
        assertThat(read()).isEqualTo(SourceReadResult.NotSupported)

        assertThat(importDir().listFiles().orEmpty()).isEmpty()
    }

    @Test
    fun aNewReadRemovesCopiesOfEarlierDocuments() {
        serve(pdf())
        val first = ((read() as SourceReadResult.Read).document as SourceDocument.Pdf).file
        serve(pdf())
        read()
        assertThat(first.exists()).isFalse()
    }

    @Test
    fun textIsReadAsStrictUtf8UpToItsOwnCap() {
        serve("\uFEFF# Kapitel 1\nÄrztlich".toByteArray())
        assertThat((read() as SourceReadResult.Read).document).isEqualTo(SourceDocument.Text("Dokument", "# Kapitel 1\nÄrztlich"))

        serve(ByteArray(101) { 'a'.code.toByte() })
        assertThat(read()).isEqualTo(SourceReadResult.TooLarge)

        serve(byteArrayOf(0x50, 0x01, 0xC3.toByte(), 0x28, 0x7F))
        assertThat(read()).isEqualTo(SourceReadResult.NotSupported)
    }

    @Test
    fun textInALegacyEncodingIsToldApartFromBinaryData() {
        serve("# Kapitel 1\nÄrztliche Hilfe bei Unterkühlung".toByteArray(Charsets.ISO_8859_1))
        assertThat(read()).isEqualTo(SourceReadResult.NotUtf8)
    }

    @Test
    fun aRendererCrashingOnADamagedPdfIsNotSupportedButCancellationPassesThrough() {
        serve(pdf())
        pages = { throw IllegalStateException("renderer") }
        assertThat(read()).isEqualTo(SourceReadResult.NotSupported)
        assertThat(importDir().listFiles().orEmpty()).isEmpty()

        serve(pdf())
        pages = { throw kotlinx.coroutines.CancellationException("left") }
        val thrown = runCatching { read() }.exceptionOrNull()
        assertThat(thrown).isInstanceOf(kotlinx.coroutines.CancellationException::class.java)
    }

    @Test
    fun theDisplayNameIsSanitizedAndShortened() {
        val name = displayName("San\u202EA " + "x".repeat(100) + ".pdf")
        assertThat(name).startsWith("SanA x")
        assertThat(name).hasLength(SourceDocument.MAX_NAME_CHARS)
        assertThat(displayName(" \u200B ")).isEqualTo("Dokument")
        assertThat(displayName(null)).isEqualTo("Dokument")
    }

    @Test
    fun onlyContentUrisAndReadableStreamsAreUsed() {
        assertThat(read("file:///sdcard/x.pdf")).isEqualTo(SourceReadResult.Unreadable)
        serve(
            object : InputStream() {
                override fun read(): Int = throw IOException("gone")
            },
        )
        assertThat(read()).isEqualTo(SourceReadResult.Unreadable)
    }

    private fun importDir() = File(context.cacheDir, "import")

    /** Serves [bytes] and counts how many were read. */
    private class CountingStream(
        private val bytes: ByteArray,
    ) : InputStream() {
        var read = 0

        override fun read(): Int = if (read < bytes.size) bytes[read++].toInt() and 0xFF else -1

        override fun read(
            b: ByteArray,
            off: Int,
            len: Int,
        ): Int {
            if (read >= bytes.size) return -1
            val n = minOf(len, bytes.size - read)
            bytes.copyInto(b, off, read, read + n)
            read += n
            return n
        }
    }

    private companion object {
        const val BUFFER = 8 * 1024
    }
}
