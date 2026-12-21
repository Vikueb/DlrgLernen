package de.vikueb.dlrglernen.ui.importing

import android.graphics.pdf.PdfDocument
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

/** PdfRenderer has no Robolectric shadow, so the real page counter runs on a device. */
@RunWith(AndroidJUnit4::class)
class RendererPageCounterTest {
    private val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir

    @Test
    fun countsThePagesOfAPdf() {
        val file = File(dir, "three.pdf")
        val document = PdfDocument()
        repeat(3) { document.finishPage(document.startPage(PdfDocument.PageInfo.Builder(100, 100, it + 1).create())) }
        file.outputStream().use(document::writeTo)
        document.close()

        assertThat(RendererPageCounter.pageCount(file)).isEqualTo(3)
        file.delete()
    }

    @Test
    fun aDamagedPdfFails() {
        val file = File(dir, "damaged.pdf").apply { writeText("%PDF-1.7 nonsense") }
        assertThrows(IOException::class.java) { RendererPageCounter.pageCount(file) }
        file.delete()
    }
}
