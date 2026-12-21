package de.vikueb.dlrglernen.ui.decks

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.format.DeckFormat
import de.vikueb.dlrglernen.domain.format.DeckFormatLimits
import de.vikueb.dlrglernen.domain.format.DeckParseResult
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.card
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

@RunWith(RobolectricTestRunner::class)
class ContentDeckExporterTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val uri = "content://test.documents/document/export"
    private val decks = FakeDeckRepository()
    private val id = DeckId("san-a")
    private val deck =
        Deck(
            id,
            "San A",
            "Sanitätslehrgang",
            3,
            Deck.Origin.BUNDLED,
            listOf(card("a1"), card("a2"), card("alt").copy(archived = true)),
            DeckCategory.SANITAETSWESEN,
        )

    private fun export(
        target: String = uri,
        format: DeckFormat = DeckFormat(),
    ): ExportResult {
        var result: ExportResult? = null
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            result = ContentDeckExporter(context, decks, format, dispatcher, dispatcher).export(id, target)
        }
        return checkNotNull(result)
    }

    private fun capture(): ByteArrayOutputStream =
        ByteArrayOutputStream().also {
            shadowOf(context.contentResolver).registerOutputStream(Uri.parse(uri), it)
        }

    @Test
    fun writesTheActiveCardsAsADeckFileThatImportsAsTheSameDeck() {
        decks.store(deck)
        val file = capture()

        assertThat(export()).isEqualTo(ExportResult.Exported)

        val json = file.toString(Charsets.UTF_8)
        assertThat(json).doesNotContain("Frage alt")
        assertThat(json).doesNotContain("bundled")
        val imported = (DeckFormat().decode(json) as DeckParseResult.Success).deck
        assertThat(imported).isEqualTo(ImportedDeck(id, "San A", "Sanitätslehrgang", 3, deck.activeCards, DeckCategory.SANITAETSWESEN))
    }

    @Test
    fun leavingTheScreenDuringTheExportStillWritesTheWholeFile() {
        decks.store(deck)
        val file = capture()

        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val exporter = ContentDeckExporter(context, decks, DeckFormat(), dispatcher, dispatcher)
            val job = launch(start = CoroutineStart.UNDISPATCHED) { exporter.export(id, uri) }
            job.cancel()
        }

        // The user already created the (empty) document; abandoning the write would leave it empty.
        assertThat(DeckFormat().decode(file.toString(Charsets.UTF_8))).isInstanceOf(DeckParseResult.Success::class.java)
    }

    @Test
    fun aDeckTooLargeForAFileIsNotWritten() {
        decks.store(deck)
        val file = capture()
        assertThat(export(format = DeckFormat(DeckFormatLimits(maxCards = 1)))).isEqualTo(ExportResult.TooLarge)
        assertThat(file.size()).isEqualTo(0)
    }

    @Test
    fun aMissingDeckOrFailingWriteFails() {
        assertThat(export()).isEqualTo(ExportResult.Failed)

        decks.store(deck)
        shadowOf(context.contentResolver).registerOutputStream(
            Uri.parse(uri),
            object : OutputStream() {
                override fun write(b: Int) = throw IOException("disk full")
            },
        )
        assertThat(export()).isEqualTo(ExportResult.Failed)
    }

    @Test
    fun onlyContentUrisAreWritten() {
        decks.store(deck)
        assertThat(export(target = "file:///sdcard/deck.json")).isEqualTo(ExportResult.Failed)
    }
}
