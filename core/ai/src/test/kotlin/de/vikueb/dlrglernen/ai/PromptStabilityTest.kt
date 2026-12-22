package de.vikueb.dlrglernen.ai

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import org.junit.Test
import java.security.MessageDigest
import java.time.Instant

/**
 * Pins the exact prompt of a request without document passages, as it was before the document search (phase 8):
 * a question without passages must be sent byte for byte as before.
 */
class PromptStabilityTest {
    private val request =
        TutorRequest(
            Card(
                CardId("mc"),
                MultipleChoice("Was zuerst?", listOf("Notruf", "Essen <b>"), setOf(0), "Weil \"wichtig\"."),
                Provenance.AUTHOR,
                sourceReference = "Kapitel 2, S. 9",
                contentFlags = listOf(ContentFlag(ContentFlag.Severity.INFO, "Alt & neu", Provenance.AI)),
            ),
            "San A",
            listOf(
                ChatMessage(ChatMessage.Role.USER, "Erste Frage?", Instant.EPOCH),
                ChatMessage(ChatMessage.Role.ASSISTANT, "Erste Antwort.", Instant.EPOCH),
            ),
            "Und dann?",
            AiSelection(AiProvider.GEMINI, AiModelChoice.BALANCED),
        )

    @Test
    fun withoutPassagesTheRequestIsByteIdenticalToBefore() {
        assertThat(TutorPrompt.system(request)).isEqualTo(TutorPrompt.SYSTEM)
        assertThat(
            sha256(GeminiCardTutor.requestBody(request)),
        ).isEqualTo("3dbdd79c3cd2964a25ad8c8abfd17446ea32920eda215147d6a3812b0769adc1")
    }

    private fun sha256(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).toHexString()
}
