package de.vikueb.dlrglernen.data.db

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.generation.CardMix
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.ReviewState
import org.junit.Test

/** Enum names are stored in the database: renaming a constant needs a migration, so this test pins them. */
class StoredNamesTest {
    @Test
    fun storedEnumNamesAreStable() {
        assertThat(Deck.Origin.entries.map { it.name }).containsExactly("BUNDLED", "USER").inOrder()
        assertThat(DeckCategory.entries.map { it.name })
            .containsExactly("SCHWIMMEN", "RETTUNGSSCHWIMMEN", "SANITAETSWESEN", "EINSATZ", "VERWALTUNG", "SONSTIGES")
            .inOrder()
        assertThat(Provenance.entries.map { it.name }).containsExactly("AUTHOR", "AI", "USER").inOrder()
        assertThat(ContentFlag.Severity.entries.map { it.name }).containsExactly("INFO", "WARNING").inOrder()
        assertThat(ReviewState.Phase.entries.map { it.name }).containsExactly("LEARNING", "REVIEW", "RELEARNING").inOrder()
        assertThat(Rating.entries.map { it.name }).containsExactly("AGAIN", "HARD", "GOOD", "EASY").inOrder()
        assertThat(ChatMessage.Role.entries.map { it.name }).containsExactly("USER", "ASSISTANT").inOrder()
        assertThat(ChatMessage.Status.entries.map { it.name }).containsExactly("COMPLETE", "STOPPED", "TRUNCATED").inOrder()
        // A resumable generation job stores its provider, model and card mix.
        assertThat(AiProvider.entries.map { it.name }).containsExactly("ANTHROPIC", "GEMINI", "OPENAI", "ON_DEVICE").inOrder()
        assertThat(AiModelChoice.entries.map { it.name }).containsExactly("BALANCED", "THOROUGH", "FAST").inOrder()
        assertThat(CardMix.entries.map { it.name }).containsExactly("MIXED", "MOSTLY_MC", "ONLY_MC", "ONLY_QA").inOrder()
    }
}
