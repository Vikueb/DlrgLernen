package de.vikueb.dlrglernen.ui.settings

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.domain.settings.ThemeMode
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.domain.update.UpdateCheck
import de.vikueb.dlrglernen.testing.FakeAiSettings
import de.vikueb.dlrglernen.testing.FakeAnswerSettings
import de.vikueb.dlrglernen.testing.FakeAppUpdates
import de.vikueb.dlrglernen.testing.FakeAppearanceSettings
import de.vikueb.dlrglernen.testing.FakeChatRepository
import de.vikueb.dlrglernen.testing.FakeOnDeviceModels
import de.vikueb.dlrglernen.testing.FakeSecretStore
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.TEST_GEMINI_KEY
import de.vikueb.dlrglernen.testing.TEST_KEY
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import java.time.Instant

private val INSTALLED = ReleaseVersion(0, 3, 0)

class SettingsViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val secrets = FakeSecretStore()
    private val settings = FakeAiSettings()
    private val chats = FakeChatRepository()
    private val appearance = FakeAppearanceSettings()
    private val answers = FakeAnswerSettings()

    private val onDevice = FakeOnDeviceModels()

    private var updates = FakeAppUpdates()

    private fun viewModel() = SettingsViewModel(secrets, settings, chats, appearance, answers, onDevice, updates, INSTALLED)

    private fun message() = ChatMessage(ChatMessage.Role.USER, "Frage", Instant.EPOCH)

    @Test
    fun showsKeySuffixModelAndChatCount() =
        runTest {
            chats.put(DeckId("san-a"), CardId("a"), message())
            chats.put(DeckId("san-a"), CardId("b"), message())
            viewModel().state.test {
                assertThat(
                    expectMostRecentItem(),
                ).isEqualTo(
                    SettingsUiState(model = AiModelChoice.BALANCED, chatCount = 2, onDevice = OnDeviceModelState.Absent(OnDeviceModel.E4B)),
                )
                secrets.key.value = TEST_KEY
                assertThat(awaitItem().keySuffix).isEqualTo("AB12")
            }
        }

    @Test
    fun theUpdateSwitchStoresTheChoiceAndANewerReleaseIsShown() =
        runTest {
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat(expectMostRecentItem().updateCheck).isFalse()

                viewModel.setUpdateCheck(true)
                assertThat(expectMostRecentItem().updateCheck).isTrue()
                assertThat(updates.check.value).isEqualTo(UpdateCheck.ON)

                updates.latest.value = ReleaseVersion(0, 4, 0)
                assertThat(expectMostRecentItem().update).isEqualTo(ReleaseVersion(0, 4, 0))

                updates.latest.value = INSTALLED
                assertThat(expectMostRecentItem().update).isNull()

                viewModel.setUpdateCheck(false)
                assertThat(expectMostRecentItem().updateCheck).isFalse()
                assertThat(updates.check.value).isEqualTo(UpdateCheck.OFF)
            }
        }

    @Test
    fun turningTheSwitchOnChecksAtOnce() =
        runTest {
            val updates = FakeAppUpdates(found = ReleaseVersion(0, 4, 0)).also { this@SettingsViewModelTest.updates = it }
            val viewModel = viewModel()

            viewModel.setUpdateCheck(true)

            viewModel.state.test { assertThat(expectMostRecentItem().update).isEqualTo(ReleaseVersion(0, 4, 0)) }
            assertThat(updates.checks).isEqualTo(1)
        }

    @Test
    fun selectingADesignStoresAndShowsIt() =
        runTest {
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat(expectMostRecentItem().themeMode).isEqualTo(ThemeMode.SYSTEM)
                viewModel.selectThemeMode(ThemeMode.DARK)
                assertThat(expectMostRecentItem().themeMode).isEqualTo(ThemeMode.DARK)
            }
            assertThat(appearance.themeMode.value).isEqualTo(ThemeMode.DARK)
        }

    @Test
    fun selectingHowToAnswerStoresAndShowsIt() =
        runTest {
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat(expectMostRecentItem().answerInput).isEqualTo(AnswerInput.BOTH)
                viewModel.selectAnswerInput(AnswerInput.SWIPE)
                assertThat(expectMostRecentItem().answerInput).isEqualTo(AnswerInput.SWIPE)
            }
            assertThat(answers.answerInput.value).isEqualTo(AnswerInput.SWIPE)
        }

    @Test
    fun stateNeverContainsTheKey() =
        runTest {
            secrets.key.value = TEST_KEY
            viewModel().state.test {
                assertThat(expectMostRecentItem().toString()).doesNotContain("testsecret")
            }
        }

    @Test
    fun selectingAModelStoresIt() =
        runTest {
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.selectModel(AiModelChoice.FAST)
                assertThat(expectMostRecentItem().model).isEqualTo(AiModelChoice.FAST)
            }
            assertThat(settings.models.value[AiProvider.ANTHROPIC]).isEqualTo(AiModelChoice.FAST)
        }

    @Test
    fun showsTheKeyOfEachProviderAndSwitchesTheActiveOne() =
        runTest {
            secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
            settings.setModel(AiProvider.GEMINI, AiModelChoice.FAST)
            val viewModel = viewModel()
            viewModel.state.test {
                val anthropic = expectMostRecentItem()
                assertThat(anthropic.provider).isEqualTo(AiProvider.ANTHROPIC)
                assertThat(anthropic.keySuffixes).containsExactly(AiProvider.GEMINI, "GE34")
                assertThat(anthropic.keySuffix).isNull()

                viewModel.selectProvider(AiProvider.GEMINI)
                val gemini = expectMostRecentItem()
                assertThat(gemini.provider).isEqualTo(AiProvider.GEMINI)
                assertThat(gemini.keySuffix).isEqualTo("GE34")
                assertThat(gemini.model).isEqualTo(AiModelChoice.FAST)

                viewModel.selectModel(AiModelChoice.THOROUGH)
                assertThat(expectMostRecentItem().model).isEqualTo(AiModelChoice.THOROUGH)
            }
            assertThat(settings.provider.value).isEqualTo(AiProvider.GEMINI)
            assertThat(settings.models.value - AiProvider.ON_DEVICE)
                .containsExactly(
                    AiProvider.ANTHROPIC,
                    AiModelChoice.BALANCED,
                    AiProvider.GEMINI,
                    AiModelChoice.THOROUGH,
                    AiProvider.OPENAI,
                    AiModelChoice.BALANCED,
                )
        }

    @Test
    fun deletesAllChatsButKeepsTheKey() =
        runTest {
            secrets.key.value = TEST_KEY
            chats.put(DeckId("san-a"), CardId("a"), message())
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.deleteAllChats()
                val deleted = expectMostRecentItem()
                assertThat(deleted.chatCount).isEqualTo(0)
                assertThat(deleted.notice).isEqualTo(SettingsNotice.CHATS_DELETED)
                viewModel.noticeShown()
                assertThat(awaitItem().notice).isNull()
            }
            assertThat(chats.clearAllCalls).isEqualTo(1)
            assertThat(secrets.key.value).isEqualTo(TEST_KEY)
        }

    @Test
    fun aFailedDeleteIsReported() =
        runTest {
            chats.put(DeckId("san-a"), CardId("a"), message())
            chats.failingClear = true
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.deleteAllChats()
                val failed = expectMostRecentItem()
                assertThat(failed.notice).isEqualTo(SettingsNotice.DELETE_FAILED)
                assertThat(failed.chatCount).isEqualTo(1)
            }
        }

    @Test
    fun unreadableStoresShowNoKeyAndNoChats() =
        runTest {
            secrets.key.value = TEST_KEY
            secrets.failing = true
            chats.failing = true
            val viewModel =
                SettingsViewModel(
                    secrets,
                    settings,
                    chats,
                    appearance,
                    answers,
                    FakeOnDeviceModels(states = flow { error("disk") }),
                    updates,
                    INSTALLED,
                )
            viewModel.state.test {
                assertThat(
                    expectMostRecentItem(),
                ).isEqualTo(SettingsUiState(model = AiModelChoice.BALANCED, chatCount = 0))
            }
        }

    @Test
    fun showsTheOnDeviceModel() =
        runTest {
            val viewModel = viewModel()
            viewModel.state.test {
                onDevice.current.value = OnDeviceModelState.Installed(OnDeviceModel.E2B)
                assertThat(expectMostRecentItem().onDevice).isEqualTo(OnDeviceModelState.Installed(OnDeviceModel.E2B))
            }
        }
}
