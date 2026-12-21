package de.vikueb.dlrglernen.ui.importing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.ValidationCode
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ValidationTextTest {
    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    private fun describe(path: String) = describeLocation(path, resources)

    @Test
    fun describesTheSpecifiedExamples() {
        assertThat(describe("$.deck.title")).isEqualTo("Deck · Titel")
        assertThat(describe("$.cards[3].question")).isEqualTo("Karte 4 · Frage")
        assertThat(describe("$.cards[3].flags[0].links[1]")).isEqualTo("Karte 4 · Hinweis 1 · Link 2")
        assertThat(describe("$")).isEqualTo("Datei")
    }

    @Test
    fun describesListsAndFileFields() {
        assertThat(describe("$.cards")).isEqualTo("Karten")
        assertThat(describe("$.cards[0]")).isEqualTo("Karte 1")
        assertThat(describe("$.cards[1].options[2]")).isEqualTo("Karte 2 · Option 3")
        assertThat(describe("$.cards[1].correct[0]")).isEqualTo("Karte 2 · Richtige Antwort 1")
        assertThat(describe("$.formatVersion")).isEqualTo("Formatversion")
        assertThat(describe("$.deck.category")).isEqualTo("Deck · Bereich")
    }

    @Test
    fun unknownPathsAreShownLiterally() {
        listOf("$.cards[x]", "$.cards[99999999999]", "$.surprise", "cards[0]", "$.cards[0].question.extra[").forEach {
            assertThat(describe(it)).isEqualTo(it)
        }
    }

    @Test
    fun everyCodeHasAGermanText() {
        val texts = ValidationCode.entries.map { resources.getString(it.text) }
        assertThat(texts).containsNoDuplicates()
        assertThat(texts).doesNotContain("")
    }
}
