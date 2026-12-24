package de.vikueb.dlrglernen.ui.incoming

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
import java.io.IOException
import java.io.InputStream

@RunWith(RobolectricTestRunner::class)
class ContentIncomingFileClassifierTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val uri = "content://files.example/document/1"

    private fun serve(text: String) = serve(text.toByteArray())

    private fun serve(bytes: ByteArray) = serve(ByteArrayInputStream(bytes))

    private fun serve(stream: InputStream) = shadowOf(context.contentResolver).registerInputStream(Uri.parse(uri), stream)

    private fun classify(target: String = uri): IncomingKind {
        var kind: IncomingKind? = null
        runTest { kind = ContentIncomingFileClassifier(context, StandardTestDispatcher(testScheduler)).classify(target) }
        return checkNotNull(kind)
    }

    @Test
    fun aPdfIsADocument() {
        serve("%PDF-1.7\n" + "x".repeat(5000))
        assertThat(classify()).isEqualTo(IncomingKind.DOCUMENT)
    }

    @Test
    fun aJsonObjectIsADeckFileAlsoWithBomAndBlanks() {
        serve("{\"format\": \"dlrg-deck\"}")
        assertThat(classify()).isEqualTo(IncomingKind.DECK_FILE)
        serve("\uFEFF \n\t{ }")
        assertThat(classify()).isEqualTo(IncomingKind.DECK_FILE)
    }

    @Test
    fun plainTextOrMarkdownIsADocument() {
        serve("# Seitenlage\n\nBei Bewusstlosigkeit …")
        assertThat(classify()).isEqualTo(IncomingKind.DOCUMENT)
    }

    @Test
    fun binaryOrEmptyFilesAreNotSupported() {
        serve(byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0, 0, 0, 13))
        assertThat(classify()).isEqualTo(IncomingKind.UNSUPPORTED)
        serve(ByteArray(0))
        assertThat(classify()).isEqualTo(IncomingKind.UNSUPPORTED)
    }

    @Test
    fun readsAtMostOneKibibyte() {
        var read = 0
        serve(
            object : InputStream() {
                override fun read(): Int = 'a'.code.also { read++ }
            },
        )
        assertThat(classify()).isEqualTo(IncomingKind.DOCUMENT)
        assertThat(read).isAtMost(1024)
    }

    @Test
    fun aFailingOrForeignUriIsUnreadable() {
        serve(
            object : InputStream() {
                override fun read(): Int = throw IOException("gone")
            },
        )
        assertThat(classify()).isEqualTo(IncomingKind.UNREADABLE)
        assertThat(classify("file:///sdcard/a.json")).isEqualTo(IncomingKind.UNREADABLE)
    }
}
