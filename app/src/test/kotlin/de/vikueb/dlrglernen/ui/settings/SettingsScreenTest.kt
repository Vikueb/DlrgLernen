package de.vikueb.dlrglernen.ui.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.domain.settings.ThemeMode
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions =
        object : SettingsActions {
            override fun selectProvider(provider: AiProvider) {
                calls += "provider $provider"
            }

            override fun selectModel(choice: AiModelChoice) {
                calls += "model $choice"
            }

            override fun deleteAllChats() {
                calls += "delete all"
            }

            override fun selectThemeMode(mode: ThemeMode) {
                calls += "theme $mode"
            }

            override fun selectAnswerInput(input: AnswerInput) {
                calls += "answer $input"
            }

            override fun noticeShown() {
                calls += "notice shown"
            }

            override fun setUpdateCheck(on: Boolean) {
                calls += "update check $on"
            }
        }

    private val opened = mutableListOf<String>()

    // Reachability (F.15): the last choice ("Dunkel") and the note at the end are in the tree while off screen,
    // inside the scrolling column, and scroll on screen at 200 % font; choosing still works there.
    @Test
    fun theEndOfTheSettingsIsReachableWithDoubleFontSize() {
        show(fontScale = 2f)
        val dark = compose.onNode(hasText("Dunkel") and hasAnyAncestor(hasScrollAction()))
        dark.assertExists().assertIsNotDisplayed()
        dark.performScrollTo().assertIsDisplayed().performClick()
        assertThat(calls).contains("theme DARK")
        compose.onNodeWithText("Im Notfall wähle 112.", substring = true).performScrollTo().assertIsDisplayed()
    }

    private fun show(
        state: SettingsUiState = SettingsUiState(),
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) {
        val uriHandler =
            object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            }
        CompositionLocalProvider(LocalUriHandler provides uriHandler) {
            SettingsScreen(
                "1.2.3",
                state,
                actions,
                onOpenApiKey = { calls += "api key" },
                onOpenPrivacy = { calls += "privacy" },
                onOpenOnDeviceModel = { calls += "model" },
                onOpenUpdateGuide = { calls += "update guide" },
                onStartTutorial = { calls += "tutorial" },
            )
        }
    }

    @Test
    fun theTutorialAndTheUpdateGuideOpenFromTheSettings() {
        show(fontScale = 2f)
        compose.onNodeWithText("Tutorial ansehen").performScrollTo().performClick()
        compose.onNodeWithText("So installierst du ein Update").performScrollTo().performClick()
        assertThat(calls).containsExactly("tutorial", "update guide").inOrder()
    }

    @Test
    fun theUpdateSwitchTurnsTheCheckOnAndOff() {
        show(fontScale = 2f)
        compose
            .onNode(hasText("Nach Updates suchen") and hasAnyAncestor(hasScrollAction()))
            .performScrollTo()
        compose
            .onNode(isToggleable() and hasText("Nach Updates suchen", substring = true))
            .assertIsOff()
            .performClick()
        assertThat(calls).containsExactly("update check true")
    }

    @Test
    fun aNewerReleaseIsShownAtTheVersionAndOpensItsPage() {
        show(SettingsUiState(updateCheck = true, update = ReleaseVersion(1, 3, 0)), fontScale = 2f)
        compose
            .onNode(isToggleable() and hasText("Nach Updates suchen", substring = true))
            .performScrollTo()
            .assertIsOn()
        compose
            .onNodeWithText("Update auf 1.3.0 verfügbar", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertThat(opened).containsExactly("https://github.com/Vikueb/DlrgLernen/releases/tag/v1.3.0")
    }

    @Test
    fun withoutAnUpdateTheVersionIsNoButton() {
        show(fontScale = 2f)
        compose.onNodeWithText("1.2.3").performScrollTo().assertHasNoClickAction()
        compose.onAllNodesWithText("verfügbar", substring = true).assertCountEquals(0)
    }

    @Test
    fun thePrivacyNoticeOpensFromAboutTheApp() {
        show(fontScale = 2f)
        compose
            .onNodeWithText("Datenschutz")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertThat(calls).containsExactly("privacy")
    }

    @Test
    fun showsTheSectionsAsHeadingsTheVersionAndTheDisclaimer() {
        show(fontScale = 2f)
        listOf("AI-Assistent", "Modell", "Darstellung", "Über die App").forEach {
            compose.onNodeWithText(it).performScrollTo().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        }
        compose.onNodeWithText("1.2.3", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("DLRG Lernen ist eine Lernhilfe", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theDesignIsARadioGroupThatSwitchesTheMode() {
        show(SettingsUiState(themeMode = ThemeMode.DARK))
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onNodeWithText("Design").performScrollTo().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNode(radio and hasText("Wie im System")).performScrollTo().assertIsNotSelected()
        compose.onNodeWithText("Folgt der Einstellung deines Geräts.").assertExists()
        compose.onNode(radio and hasText("Hell")).performScrollTo().assertIsNotSelected()
        compose.onNode(radio and hasText("Dunkel")).performScrollTo().assertIsSelected()

        compose.onNode(radio and hasText("Hell")).performClick()
        assertThat(calls).containsExactly("theme LIGHT")
    }

    @Test
    fun howToAnswerIsARadioGroup() {
        show()
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onNode(radio and hasText("Wischen und Knöpfe")).performScrollTo().assertIsSelected()
        compose.onNode(radio and hasText("Nur Knöpfe")).performScrollTo().performClick()
        assertThat(calls).containsExactly("answer BUTTONS")
    }

    @Test
    fun apiKeyRowShowsWhetherAKeyIsStoredAndOpensTheKeyScreen() {
        show(SettingsUiState())
        compose.onNodeWithText("Nicht hinterlegt").assertIsDisplayed()
        compose.onNodeWithText("API-Schlüssel für Anthropic (Claude)").performScrollTo().performClick()
        assertThat(calls).containsExactly("api key")
    }

    @Test
    fun storedKeyShowsOnlyItsSuffix() {
        show(SettingsUiState(keySuffixes = mapOf(AiProvider.ANTHROPIC to "AB12")))
        compose.onNodeWithText("Hinterlegt · sk-ant-…AB12").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun providerChoiceShowsEachKeyAndSwitchesTheProvider() {
        show(SettingsUiState(keySuffixes = mapOf(AiProvider.GEMINI to "GE34")))
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onNodeWithText("Anbieter").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNode(radio and hasText("Anthropic (Claude)")).assertIsSelected()
        compose.onNode(radio and hasText("Google Gemini")).assertIsNotSelected()
        compose.onNodeWithText("Schlüssel hinterlegt · …GE34").assertIsDisplayed()
        // Anthropic and OpenAI have none; the on-device model needs none.
        compose.onAllNodesWithText("Kein Schlüssel hinterlegt").assertCountEquals(2)
        compose.onNodeWithText("Modell nicht geladen").assertIsDisplayed()
        compose.onNodeWithText("Datennutzung bei Google").assertDoesNotExist()
        compose.onNodeWithText("Datennutzung bei OpenAI").assertDoesNotExist()
        compose.onNode(radio and hasText("OpenAI (GPT)")).assertIsNotSelected()

        compose.onNode(radio and hasText("Google Gemini")).performClick()
        compose.onNode(radio and hasText("OpenAI (GPT)")).performClick()
        assertThat(calls).containsExactly("provider GEMINI", "provider OPENAI").inOrder()
    }

    @Test
    fun withGeminiTheKeyModelsAndDataUseAreGooglesOwn() {
        show(SettingsUiState(provider = AiProvider.GEMINI, keySuffixes = mapOf(AiProvider.GEMINI to "GE34")))
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onNodeWithText("Datennutzung bei Google").performScrollTo().assertIsDisplayed()
        // Since 5b.3 Gemini creates cards too.
        compose.onNodeWithText("nur mit Anthropic", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Nur für Volljährige mit eigenem Google-Konto", substring = true).assertExists()
        compose.onNodeWithText("Gib deinen Schlüssel nicht an andere weiter", substring = true).assertExists()
        compose.onNodeWithText("Für die Weitergabe an andere verlangt Google die bezahlte Stufe.").assertExists()
        compose.onNodeWithText("API-Schlüssel für Google Gemini").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Hinterlegt · …GE34").assertIsDisplayed()
        compose.onNode(radio and hasText("Ausgewogen (Gemini Helium)")).performScrollTo().assertIsSelected()
        compose.onNode(radio and hasText("Gründlich (Gemini 4 Neon)")).performScrollTo().assertIsNotSelected()
        compose.onNodeWithText("Für knifflige Fragen. Höchste Kosten, nur mit aktivierter Abrechnung.").assertExists()
        compose.onNode(radio and hasText("Schnell (Gemini 3.5 Flash-Lite)")).performScrollTo().assertIsNotSelected()
    }

    @Test
    fun withOpenAiTheKeyModelsAndDataUseAreOpenAisOwn() {
        show(SettingsUiState(provider = AiProvider.OPENAI, keySuffixes = mapOf(AiProvider.OPENAI to "OA56")))
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onNode(radio and hasText("OpenAI (GPT)")).performScrollTo().assertIsSelected()
        compose.onNodeWithText("Datennutzung bei OpenAI").performScrollTo().assertIsDisplayed()
        compose
            .onNodeWithText(
                "nutzt OpenAI deine Fragen, Unterlagen und die Antworten nicht zum Training",
                substring = true,
            ).assertExists()
        compose.onNodeWithText("bis zu 30 Tage", substring = true).assertExists()
        compose
            .onNodeWithText(
                "ab 13 Jahren (oder dem Mindestalter deines Landes); unter 18 nur mit Zustimmung der Eltern",
                substring = true,
            ).assertExists()
        compose.onNodeWithText("Datennutzung bei Google").assertDoesNotExist()
        compose.onNodeWithText("Volljährige", substring = true).assertDoesNotExist()
        compose.onNodeWithText("API-Schlüssel für OpenAI (GPT)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Hinterlegt · sk-…OA56").assertIsDisplayed()
        compose.onNode(radio and hasText("Ausgewogen (GPT-6.2 Sol)")).performScrollTo().assertIsSelected()
        compose.onNode(radio and hasText("Gründlich (GPT-6.3 Astra)")).performScrollTo().assertIsNotSelected()
        compose.onNode(radio and hasText("Schnell (GPT-6 Luna)")).performScrollTo().assertIsNotSelected()
        compose.onNodeWithText("Für knifflige Fragen. Höchste Kosten.").assertExists()
    }

    @Test
    fun theOnDeviceModelReplacesKeyAndTiers() {
        show(SettingsUiState(provider = AiProvider.ON_DEVICE, onDevice = OnDeviceModelState.Installed(OnDeviceModel.E4B)))
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onNode(radio and hasText("Auf dem Gerät (experimentell)")).performScrollTo().assertIsSelected()
        compose.onAllNodesWithText("Gemma 4 E4B geladen").assertCountEquals(2)
        compose.onNodeWithText("API-Schlüssel für", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Ausgewogen (Sonnet)").assertDoesNotExist()

        compose.onNodeWithText("Modell auf dem Gerät").performScrollTo().performClick()
        assertThat(calls).containsExactly("model")
    }

    @Test
    fun anUnsuitedDeviceGreysTheOnDeviceProviderOut() {
        show(SettingsUiState(onDevice = OnDeviceModelState.Unsupported))
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onNode(radio and hasText("Auf dem Gerät (experimentell)")).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Auf diesem Gerät nicht verfügbar").assertIsDisplayed()
    }

    @Test
    fun modelChoiceIsARadioGroupWithExactlyOneSelection() {
        show(SettingsUiState(model = AiModelChoice.BALANCED))
        val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)
        compose.onNode(radio and hasText("Ausgewogen (Sonnet)")).performScrollTo().assertIsSelected()
        compose.onNode(radio and hasText("Gründlich (Opus)")).performScrollTo().assertIsNotSelected()
        compose.onNode(radio and hasText("Schnell (Haiku)")).performScrollTo().assertIsNotSelected()
        compose.onNodeWithText("Kurze Antworten, sehr schnell. Geringste Kosten.").assertExists()

        compose.onNode(radio and hasText("Schnell (Haiku)")).performClick()
        assertThat(calls).containsExactly("model FAST")
    }

    @Test
    fun withoutChatsDeletingIsDisabled() {
        show(SettingsUiState(chatCount = 0))
        compose.onNodeWithText("Keine Chats gespeichert").performScrollTo()
        compose.onNode(hasText("Alle Chats löschen")).assertIsNotEnabled()
    }

    @Test
    fun deletingAllChatsAsksFirst() {
        show(SettingsUiState(chatCount = 3))
        compose.onNodeWithText("3 Karten mit Chat").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Alle Chats löschen").performClick()
        compose.onNodeWithText("Alle Chats löschen?").assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").performClick()
        assertThat(calls).isEmpty()

        compose.onNodeWithText("Alle Chats löschen").performClick()
        compose.onNodeWithText("Alle löschen").performClick()
        assertThat(calls).containsExactly("delete all")
        // Reported only once the view model says it is done.
        compose.onNodeWithText("Alle Chats gelöscht").assertDoesNotExist()
    }

    @Test
    fun deletingIsReportedOnceDone() {
        show(SettingsUiState(notice = SettingsNotice.CHATS_DELETED))
        compose.onNodeWithText("Alle Chats gelöscht").assertIsDisplayed()
        assertThat(calls).containsExactly("notice shown")
    }

    @Test
    fun aFailedDeleteIsReported() {
        show(SettingsUiState(chatCount = 2, notice = SettingsNotice.DELETE_FAILED))
        compose.onNodeWithText("Chats konnten nicht gelöscht werden.").assertIsDisplayed()
    }

    @Test
    fun oneChatUsesTheSingular() {
        show(SettingsUiState(chatCount = 1))
        compose.onNodeWithText("1 Karte mit Chat").performScrollTo().assertIsDisplayed()
    }
}
