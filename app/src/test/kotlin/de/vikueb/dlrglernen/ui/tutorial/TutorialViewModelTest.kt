package de.vikueb.dlrglernen.ui.tutorial

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.tutorial.TutorialStatus
import de.vikueb.dlrglernen.domain.update.UpdateCheck
import de.vikueb.dlrglernen.testing.FakeAppUpdates
import de.vikueb.dlrglernen.testing.FakeDeckRepository
import de.vikueb.dlrglernen.testing.FakeTutorialProgress
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TutorialViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val progress = FakeTutorialProgress()
    private val decks = FakeDeckRepository()
    private val updates = FakeAppUpdates()
    private val deck = DeckSummary(DeckId("eigen"), "Eigenes", "", Deck.Origin.USER, 1, 3)

    private fun viewModel(savedState: SavedStateHandle = SavedStateHandle()) = TutorialViewModel(savedState, progress, decks, updates)

    private fun started(
        fromLauncher: Boolean = true,
        savedState: SavedStateHandle = SavedStateHandle(),
    ) = viewModel(savedState).also { it.decide(fromLauncher) }

    private val welcome = TutorialState.Showing(TutorialStop.WELCOME)

    @Test
    fun aNewInstallationStartsWithTheTutorialUntilItIsFinished() {
        val viewModel = viewModel()
        assertThat(viewModel.state.value).isEqualTo(TutorialState.Undecided)
        viewModel.decide(fromLauncher = true)
        assertThat(viewModel.state.value).isEqualTo(welcome)
        // Closed in the middle: it starts again.
        assertThat(started().state.value).isEqualTo(welcome)

        viewModel.finish()

        assertThat(viewModel.state.value).isEqualTo(TutorialState.Hidden)
        assertThat(started().state.value).isEqualTo(TutorialState.Hidden)
    }

    @Test
    fun anAppAlreadyInUseDoesNotShowItByItself() {
        decks.summaries.value = listOf(deck)
        assertThat(started().state.value).isEqualTo(TutorialState.Hidden)
        assertThat(progress.status.value).isEqualTo(TutorialStatus.DONE)
    }

    @Test
    fun anAnsweredUpdateQuestionMeansTheAppIsInUseToo() {
        updates.check.value = UpdateCheck.OFF
        assertThat(started().state.value).isEqualTo(TutorialState.Hidden)
        assertThat(progress.status.value).isEqualTo(TutorialStatus.DONE)
    }

    @Test
    fun aFileComesFirstAndTheTutorialAtTheNextStartEvenWithTheImportedDeck() {
        assertThat(started(fromLauncher = false).state.value).isEqualTo(TutorialState.Hidden)
        decks.summaries.value = listOf(deck)
        assertThat(started().state.value).isEqualTo(TutorialState.Showing(TutorialStop.WELCOME, hasDecks = true))
    }

    @Test
    fun aRecreatedActivityOrProcessKeepsTheStep() {
        val savedState = SavedStateHandle()
        val viewModel = started(savedState = savedState)
        viewModel.show(TutorialStop.OPTIONS)
        viewModel.decide(fromLauncher = true)
        assertThat(viewModel.state.value).isEqualTo(TutorialState.Showing(TutorialStop.OPTIONS))
        assertThat(started(savedState = savedState).state.value).isEqualTo(TutorialState.Showing(TutorialStop.OPTIONS))
    }

    @Test
    fun whatIsStoredMeanwhileShowsInTheTutorial() {
        val viewModel = started()
        viewModel.show(TutorialStop.ADD_DECK)
        decks.summaries.value = listOf(deck)
        assertThat(viewModel.state.value).isEqualTo(TutorialState.Showing(TutorialStop.ADD_DECK, hasDecks = true))

        viewModel.answerUpdateCheck(true)

        assertThat(updates.check.value).isEqualTo(UpdateCheck.ON)
        assertThat(updates.checks).isEqualTo(1)
        assertThat(viewModel.state.value).isEqualTo(TutorialState.Showing(TutorialStop.ADD_DECK, hasDecks = true, UpdateCheck.ON))
    }

    @Test
    fun itCanBeStartedAgainLater() {
        progress.status.value = TutorialStatus.DONE
        val viewModel = started()
        assertThat(viewModel.state.value).isEqualTo(TutorialState.Hidden)
        viewModel.show(TutorialStop.WELCOME)
        assertThat(viewModel.state.value).isEqualTo(welcome)
    }

    @Test
    fun unreadableDecksDoNotDecideAnythingForGood() {
        decks.failing = true
        val viewModel = started()
        assertThat(viewModel.state.value).isEqualTo(TutorialState.Hidden)
        assertThat(progress.status.value).isNull()
        // Started by hand it works all the same.
        viewModel.show(TutorialStop.WELCOME)
        assertThat(viewModel.state.value).isEqualTo(welcome)
    }

    @Test
    fun finishingWorksForThisStartEvenIfItCannotBeStored() {
        val viewModel = started()
        progress.failing = true
        viewModel.finish()
        assertThat(viewModel.state.value).isEqualTo(TutorialState.Hidden)
    }
}
