package de.vikueb.dlrglernen.ui.study

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.domain.settings.AnswerSettings
import de.vikueb.dlrglernen.testing.FakeAnswerSettings
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import kotlinx.coroutines.flow.flow
import org.junit.Rule
import org.junit.Test

class AnswerInputViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val settings = FakeAnswerSettings()

    @Test
    fun asksUntilTheLearnerChose() {
        val viewModel = AnswerInputViewModel(settings)
        assertThat(viewModel.state.value).isEqualTo(AnswerInputState(AnswerInput.BOTH, ask = true))
        viewModel.choose(AnswerInput.SWIPE)
        assertThat(viewModel.state.value).isEqualTo(AnswerInputState(AnswerInput.SWIPE, ask = false))
        assertThat(settings.answerInput.value).isEqualTo(AnswerInput.SWIPE)
    }

    @Test
    fun aStoredChoiceIsNotAskedAgain() {
        settings.answerInput.value = AnswerInput.BUTTONS
        assertThat(AnswerInputViewModel(settings).state.value).isEqualTo(AnswerInputState(AnswerInput.BUTTONS, ask = false))
    }

    @Test
    fun aChoiceThatCannotBeStoredStillAppliesToTheSession() {
        settings.failing = true
        val viewModel = AnswerInputViewModel(settings)
        viewModel.choose(AnswerInput.BUTTONS)
        assertThat(viewModel.state.value).isEqualTo(AnswerInputState(AnswerInput.BUTTONS, ask = false))
    }

    @Test
    fun unreadableSettingsUseTheDefaultWithoutAsking() {
        val unreadable =
            object : AnswerSettings {
                override val answerInput = flow<AnswerInput?> { error("disk") }

                override suspend fun setAnswerInput(input: AnswerInput) = Unit
            }
        assertThat(AnswerInputViewModel(unreadable).state.value).isEqualTo(AnswerInputState(AnswerInput.BOTH, ask = false))
    }
}
