package de.vikueb.dlrglernen.ui.importing

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
class ContentDocumentReaderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val uri = "content://test.documents/document/1"

    private fun serve(stream: InputStream) = shadowOf(context.contentResolver).registerInputStream(Uri.parse(uri), stream)

    private fun runRead(
        maxBytes: Int = MAX,
        target: String = uri,
    ) = runTest { result = ContentDocumentReader(context, StandardTestDispatcher(testScheduler)).readText(target, maxBytes) }

    private var result: TextDocument? = null

    @Test
    fun readsUtf8TextAndRemovesTheByteOrderMark() {
        serve(ByteArrayInputStream("\uFEFF{\"ä\": 1}".toByteArray()))
        runRead()
        assertThat(result).isEqualTo(TextDocument.Text("{\"ä\": 1}"))
    }

    @Test
    fun stopsReadingOneByteAfterTheCap() {
        val stream = CountingStream(MAX + 1_000)
        serve(stream)
        runRead()
        assertThat(result).isEqualTo(TextDocument.TooLarge)
        assertThat(stream.read).isAtMost(MAX + 1 + BUFFER)
    }

    @Test
    fun acceptsAFileOfExactlyTheCap() {
        serve(CountingStream(MAX))
        runRead()
        assertThat(result).isInstanceOf(TextDocument.Text::class.java)
    }

    @Test
    fun invalidUtf8OrNulCharactersAreNotText() {
        serve(ByteArrayInputStream(byteArrayOf(0x7B, 0xC3.toByte(), 0x28, 0x7D)))
        runRead()
        assertThat(result).isEqualTo(TextDocument.NotText)

        serve(ByteArrayInputStream("{\u0000}".toByteArray()))
        runRead()
        assertThat(result).isEqualTo(TextDocument.NotText)
    }

    @Test
    fun onlyContentUrisAreRead() {
        runRead(target = "http://evil.example/deck.json")
        assertThat(result).isEqualTo(TextDocument.Unreadable)
        runRead(target = "file:///data/data/de.vikueb.dlrglernen/databases/dlrg.db")
        assertThat(result).isEqualTo(TextDocument.Unreadable)
    }

    @Test
    fun aFailingStreamIsUnreadable() {
        serve(
            object : InputStream() {
                override fun read(): Int = throw java.io.IOException("gone")
            },
        )
        runRead()
        assertThat(result).isEqualTo(TextDocument.Unreadable)
    }

    /** Serves [size] bytes of `a` and counts how many were read. */
    private class CountingStream(
        private val size: Int,
    ) : InputStream() {
        var read = 0

        override fun read(): Int = if (read < size) 'a'.code.also { read++ } else -1

        override fun read(
            b: ByteArray,
            off: Int,
            len: Int,
        ): Int {
            if (read >= size) return -1
            val n = minOf(len, size - read)
            b.fill('a'.code.toByte(), off, off + n)
            read += n
            return n
        }
    }

    private companion object {
        const val MAX = 64 * 1024
        const val BUFFER = 8 * 1024
    }
}
