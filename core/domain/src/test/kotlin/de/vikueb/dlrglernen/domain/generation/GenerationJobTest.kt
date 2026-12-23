package de.vikueb.dlrglernen.domain.generation

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import org.junit.Test
import java.time.Instant

class GenerationJobTest {
    private val job =
        GenerationJob(
            DeckId("skript"),
            "Skript",
            DeckCategory.SONSTIGES,
            existing = null,
            existingTitle = null,
            AiSelection(AiProvider.GEMINI, AiModelChoice.BALANCED),
            CardMix.DEFAULT,
            JobDocument("Skript.pdf", pages = 8),
            chunks = 2,
            JobProgress(nextChunk = 1),
            Instant.EPOCH,
        )

    @Test
    fun aJobIsCompleteOnceEveryChunkIsDone() {
        assertThat(job.complete).isFalse()
        assertThat(job.copy(progress = JobProgress(nextChunk = 2)).complete).isTrue()
    }

    @Test
    fun theDeckListNamesTheDeckTheCardsGoTo() {
        assertThat(job.deckTitle).isEqualTo("Skript")
        assertThat(job.copy(existing = DeckId("san-a"), existingTitle = "San A").deckTitle).isEqualTo("San A")
    }
}
