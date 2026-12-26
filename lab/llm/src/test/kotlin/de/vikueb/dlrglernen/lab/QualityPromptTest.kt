package de.vikueb.dlrglernen.lab

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.DeviationMarker
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import org.junit.Test
import java.io.File

class QualityPromptTest {
    private val card =
        Card(CardId("k1"), QuestionAnswer("Wie lagerst du bei Atemnot?", "Oberkörper hoch"), Provenance.AUTHOR, sourceReference = "S. 27")

    private val text =
        "Atmung\nBei Atemnot den Oberkörper hoch lagern und die Arme aufstützen lassen.\n27" +
            "\u000C" + "Kreislauf\nBeim Kreislaufstillstand sofort mit der Herzdruckmassage beginnen.\n28"

    @Test
    fun `the document text is split into passages per page with the printed page numbers`() {
        val passages = documentPassages(text)

        assertThat(passages.map { it.citation }).containsExactly("S. 27", "S. 28").inOrder()
        assertThat(passages.first().text).contains("Arme aufstützen")
    }

    @Test
    fun `only the card goes into the prompt without passages`() {
        val prompt = qualityPrompt(card, "San A", "Warum die Arme?", passages = emptyList())

        assertThat(prompt.user).contains("<karte>")
        assertThat(prompt.user).doesNotContain("<unterlage")
        assertThat(prompt.user).endsWith("Warum die Arme?")
    }

    @Test
    fun `matching passages go before the question and their rules into the system prompt`() {
        val passages = documentPassages(text).take(1)

        val prompt = qualityPrompt(card, "San A", "Warum die Arme?", passages)

        assertThat(prompt.user).contains("<stelle seite=\"S. 27\">")
        assertThat(prompt.system).contains("<unterlage>")
    }

    @Test
    fun `the local prompt has no guideline block but the same card and passages`() {
        val passages = documentPassages(text).take(1)

        val prompt = localPrompt(card, "San A", "Warum die Arme?", passages)

        assertThat(prompt.system).doesNotContain(DeviationMarker.OPEN)
        assertThat(prompt.system.length).isLessThan(qualityPrompt(card, "San A", "Warum die Arme?", passages).system.length / 2)
        assertThat(prompt.user).isEqualTo(qualityPrompt(card, "San A", "Warum die Arme?", passages).user)
    }

    @Test
    fun `the model name picks the model file`() {
        assertThat(modelFile("e4b")).isEqualTo("gemma-4-E4B-it.litertlm")
        assertThat(modelFile(null)).isEqualTo("gemma-4-E2B-it.litertlm")
    }

    @Test
    fun `every card of the quality set is in the bundled San A deck`() {
        // Unit tests run in the module folder; the deck is the app's bundled asset.
        val ids = sanADeck(File("../../app/src/main/assets/decks/san-a.json").readText()).cards.map { it.id.value }

        assertThat(ids).containsAtLeastElementsIn(QUALITY_SET.map { it.cardId })
        assertThat(QUALITY_SET).hasSize(20)
    }
}
