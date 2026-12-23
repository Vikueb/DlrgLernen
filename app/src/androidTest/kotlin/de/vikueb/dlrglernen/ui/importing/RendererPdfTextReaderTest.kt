package de.vikueb.dlrglernen.ui.importing

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.document.Bm25Index
import de.vikueb.dlrglernen.domain.document.DocumentLimits
import de.vikueb.dlrglernen.domain.document.PassageQuery
import de.vikueb.dlrglernen.domain.document.SourcePage
import de.vikueb.dlrglernen.domain.document.SourcePassage
import de.vikueb.dlrglernen.domain.document.printedPageLabels
import de.vikueb.dlrglernen.domain.document.selectPassages
import de.vikueb.dlrglernen.domain.document.splitPassages
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** `PdfRenderer.Page.getTextContents()` has no Robolectric shadow, so the text reader runs on a device (API 35+). */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.VANILLA_ICE_CREAM)
class RendererPdfTextReaderTest {
    private val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir

    @Test
    fun readsTheTextOfEachPage() {
        val file = File(dir, "text.pdf")
        val document = PdfDocument()
        val paint = Paint().apply { textSize = 12f }
        listOf("Die stabile Seitenlage", "Der Guedeltubus").forEachIndexed { index, line ->
            val page = document.startPage(PdfDocument.PageInfo.Builder(300, 200, index + 1).create())
            page.canvas.drawText(line, 20f, 40f, paint)
            page.canvas.drawText("${index + 1}", 20f, 180f, paint)
            document.finishPage(page)
        }
        file.outputStream().use(document::writeTo)
        document.close()

        val pages = (RendererPdfTextReader.read(file, PdfTextLimits.of(DocumentLimits())) as PdfText.Pages).pages

        assertThat(pages).hasSize(2)
        assertThat(pages[0]).contains("Die stabile Seitenlage")
        assertThat(pages[1]).contains("Der Guedeltubus")
        file.delete()
    }
}

/**
 * The whole way of the San A handbook on a device: text per page, printed page numbers, search. The PDF is not in Git
 * (DLRG copyright); without it on the maintainer's machine the test APK lacks it and the test is skipped.
 */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = Build.VERSION_CODES.VANILLA_ICE_CREAM)
class SanAHandbookOnDeviceTest {
    @Test
    fun theHandbookIsReadWithItsPagesAndFound() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val assets = instrumentation.context.assets
        assumeTrue("the San A handbook is not in this test APK", HANDBOOK in assets.list("").orEmpty())
        val file = File(instrumentation.targetContext.cacheDir, "san-a.pdf")
        assets
            .open(HANDBOOK)
            .use { input -> file.outputStream().use(input::copyTo) }

        val started = System.nanoTime()
        val pages = (RendererPdfTextReader.read(file, PdfTextLimits.of(DocumentLimits())) as PdfText.Pages).pages
        val read = (System.nanoTime() - started) / 1_000_000
        val labels = printedPageLabels(pages)
        val passages =
            splitPassages(pages.mapIndexed { index, text -> SourcePage(index, labels[index], text) }, pdf = true)
                .map { SourcePassage(it.ordinal.toLong(), 1, "San A", it.ordinal, it.pageIndex, it.pageLabel, it.text) }
        val index = Bm25Index(passages)
        val found = selectPassages(index, PassageQuery("Wie bestimme ich die Größe des Guedeltubus?"))
        Log.i(
            "SanAHandbook",
            "pages=${pages.size} read=${read}ms chars=${passages.sumOf { it.text.length }} labels=${labels.count { it != null }}",
        )

        assertThat(pages).hasSize(82)
        assertThat(labels.count { it != null }).isAtLeast(70)
        assertThat(found.map { it.pageLabel }).contains("22")
        file.delete()
    }

    private companion object {
        const val HANDBOOK = "TeilnehmerunterlageSan_A_2021.pdf"
    }
}
