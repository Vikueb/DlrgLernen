package de.vikueb.dlrglernen.ui.update

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.domain.update.UpdateCheck
import de.vikueb.dlrglernen.testing.FakeAppUpdates
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class UpdateViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val installed = ReleaseVersion(0, 3, 0)
    private val newer = ReleaseVersion(0, 4, 0)

    private fun viewModel(updates: FakeAppUpdates) = UpdateViewModel(updates, installed)

    private suspend fun UpdateViewModel.prompt() = state.first { it != null }

    @Test
    fun theFirstStartAsksOnceWhetherToCheck() =
        runTest {
            val updates = FakeAppUpdates(found = newer)
            val viewModel = viewModel(updates)
            assertThat(viewModel.prompt()).isEqualTo(UpdatePrompt.AskToCheck)
            assertThat(updates.checks).isEqualTo(0)

            viewModel.answer(check = true)

            assertThat(updates.check.value).isEqualTo(UpdateCheck.ON)
            assertThat(updates.checks).isEqualTo(1)
            assertThat(viewModel.prompt()).isEqualTo(UpdatePrompt.Offer(newer))
        }

    @Test
    fun noMeansNoRequest() =
        runTest {
            val updates = FakeAppUpdates(found = newer)
            val viewModel = viewModel(updates)

            viewModel.answer(check = false)

            assertThat(updates.check.value).isEqualTo(UpdateCheck.OFF)
            assertThat(updates.checks).isEqualTo(0)
            assertThat(viewModel.prompt()).isEqualTo(UpdatePrompt.None)
        }

    @Test
    fun closingTheQuestionAsksAgainAtTheNextStart() =
        runTest {
            val updates = FakeAppUpdates()
            val viewModel = viewModel(updates)

            viewModel.postpone()

            assertThat(viewModel.prompt()).isEqualTo(UpdatePrompt.None)
            assertThat(updates.check.value).isEqualTo(UpdateCheck.UNDECIDED)
            assertThat(viewModel(updates).prompt()).isEqualTo(UpdatePrompt.AskToCheck)
        }

    @Test
    fun aStartChecksWhenDueAndOffersANewerRelease() =
        runTest {
            val updates = FakeAppUpdates(UpdateCheck.ON, found = newer)

            assertThat(viewModel(updates).prompt()).isEqualTo(UpdatePrompt.Offer(newer))
            assertThat(updates.checks).isEqualTo(1)
        }

    @Test
    fun theInstalledOrAnOlderReleaseIsNoOffer() =
        runTest {
            listOf(installed, ReleaseVersion(0, 2, 9)).forEach {
                assertThat(viewModel(FakeAppUpdates(UpdateCheck.ON, found = it)).prompt()).isEqualTo(UpdatePrompt.None)
            }
        }

    @Test
    fun closingTheOfferShowsItAgainAtTheNextStart() =
        runTest {
            val updates = FakeAppUpdates(UpdateCheck.ON, found = newer)
            val viewModel = viewModel(updates)
            assertThat(viewModel.prompt()).isEqualTo(UpdatePrompt.Offer(newer))

            viewModel.postpone()

            assertThat(viewModel.prompt()).isEqualTo(UpdatePrompt.None)
            assertThat(updates.dismissed.value).isNull()
        }

    @Test
    fun notNowSilencesThisVersionButNotTheNext() =
        runTest {
            val updates = FakeAppUpdates(UpdateCheck.ON, found = newer)
            val viewModel = viewModel(updates)

            viewModel.notNow(newer)
            assertThat(viewModel.prompt()).isEqualTo(UpdatePrompt.None)

            updates.latest.value = ReleaseVersion(0, 4, 1)
            assertThat(viewModel.prompt()).isEqualTo(UpdatePrompt.Offer(ReleaseVersion(0, 4, 1)))
        }
}
