package de.vikueb.dlrglernen.ui.decks

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.generation.CardMix
import de.vikueb.dlrglernen.domain.generation.GenerationJob
import de.vikueb.dlrglernen.domain.generation.JobDocument
import de.vikueb.dlrglernen.domain.generation.JobProgress
import de.vikueb.dlrglernen.domain.generation.JobSummary
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.testing.FakeGenerationJobStore
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.card
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class JobOfferViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val jobs = FakeGenerationJobStore()

    @Test
    fun theStoredJobIsOfferedUntilItIsDiscarded() =
        runTest {
            val viewModel = JobOfferViewModel(jobs)
            viewModel.job.test {
                assertThat(awaitItem()).isNull()
                jobs.stored.value =
                    GenerationJob(
                        DeckId("skript"),
                        "Skript",
                        DeckCategory.SONSTIGES,
                        existing = null,
                        existingTitle = null,
                        AiSelection(AiProvider.GEMINI, AiModelChoice.BALANCED),
                        CardMix.MIXED,
                        JobDocument("Skript.pdf", pages = 48),
                        chunks = 3,
                        JobProgress(1, listOf(card("a"))),
                        Instant.EPOCH,
                    )
                assertThat(awaitItem()).isEqualTo(JobSummary("Skript", 1, 3, 1))

                viewModel.discard()

                assertThat(awaitItem()).isNull()
                assertThat(jobs.stored.value).isNull()
            }
        }
}
