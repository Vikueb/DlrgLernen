package de.vikueb.dlrglernen.ui.settings

import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.core.view.children
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.testing.TEST_GEMINI_KEY
import de.vikueb.dlrglernen.testing.TEST_KEY
import de.vikueb.dlrglernen.testing.TEST_OPENAI_KEY
import de.vikueb.dlrglernen.ui.setThemed
import de.vikueb.dlrglernen.ui.theme.DlrgTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val GEMINI_CONSENT = "Ich bin mindestens 18 Jahre alt, nutze meinen eigenen Gemini-API-Schlüssel"

@RunWith(RobolectricTestRunner::class)
class ApiKeyScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val actions = RecordingKeyActions()
    private val noKey = ApiKeyUiState(loading = false)
    private val stored = ApiKeyUiState(keySuffix = "AB12", loading = false)
    private var backs = 0

    private fun show(
        state: ApiKeyUiState,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) { ApiKeyScreen(state, actions, onBack = { backs++ }) }

    /** Whether the field draws its text as dots (the accessibility layer then withholds it, too). */
    private fun obfuscated(expected: Boolean) =
        SemanticsMatcher("password obfuscated = $expected") { node ->
            node.config.any { it.key.name == "IsPasswordObfuscated" && it.value == expected }
        }

    /** The view the keyboard talks to (the compose host, once a field has started an input session). */
    private fun textEditor(view: View): View? =
        if (view.onCheckIsTextEditor()) {
            view
        } else {
            (view as? ViewGroup)?.children?.firstNotNullOfOrNull(::textEditor)
        }

    private fun field() = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))

    @Test
    fun withoutAKeyTheEmptyEntryIsShownAndSavingNeedsInput() {
        show(noKey)
        compose.onNodeWithText("Kein Schlüssel hinterlegt").assertIsDisplayed()
        compose.onNodeWithText("Ohne Schlüssel funktioniert alles außer dem AI-Chat und „Aus Dokument erstellen“.").assertIsDisplayed()
        field().assertIsDisplayed()
        compose.onNodeWithText("Prüfen und speichern").assertIsNotEnabled()
    }

    @Test
    fun aStoredKeyShowsOnlyItsLastFourCharacters() {
        show(stored.copy(check = StoredKeyCheck.VALID))
        compose.onNodeWithText("sk-ant-…AB12").assertIsDisplayed()
        compose.onNodeWithContentDescription("Gespeicherter Schlüssel, endet auf A B 1 2").assertExists()
        compose.onNodeWithText("Geprüft – funktioniert").assertIsDisplayed()
        field().assertDoesNotExist()
        compose.onAllNodesWithText(TEST_KEY.value.takeLast(5), substring = true).fetchSemanticsNodes().let { assertThat(it).isEmpty() }
    }

    @Test
    fun theEntryIsHiddenUntilShown() {
        show(noKey)
        field().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        field().performTextInput(TEST_KEY.value)
        field().assert(obfuscated(true))

        compose.onNodeWithContentDescription("Schlüssel anzeigen").performClick()
        field().assert(obfuscated(false))
        compose.onNodeWithContentDescription("Schlüssel verbergen").assertExists()
    }

    @Test
    fun geminiHasItsOwnTitleFormatLinkAndDataUseNotice() {
        show(ApiKeyUiState(provider = AiProvider.GEMINI, keySuffix = "GE34", loading = false))
        compose.onNodeWithText("API-Schlüssel – Google Gemini").assertIsDisplayed()
        compose.onNodeWithText("…GE34").assertIsDisplayed()
        compose.onNodeWithText("Quelle öffnen · aistudio.google.com").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("In der kostenlosen Stufe darf Google sie zur Verbesserung", substring = true).performScrollTo()
        compose.onNodeWithText("sk-ant", substring = true).assertDoesNotExist()
        compose
            .onNodeWithText(
                "Nur für Volljährige mit eigenem Google-Konto (Bedingungen von Google). Gib deinen Schlüssel nicht an " +
                    "andere weiter (z. B. Kursteilnehmende).",
            ).performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun openAiHasItsOwnTitleFormatLinkAndDataUseNotice() {
        show(ApiKeyUiState(provider = AiProvider.OPENAI, keySuffix = "OA56", loading = false))
        compose.onNodeWithText("API-Schlüssel – OpenAI (GPT)").assertIsDisplayed()
        compose.onNodeWithText("sk-…OA56").assertIsDisplayed()
        compose.onNodeWithText("Quelle öffnen · platform.openai.com").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("über dein OpenAI-Konto", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("an OpenAI gesendet", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("bis zu 30 Tage", substring = true).performScrollTo().assertIsDisplayed()
        compose
            .onNodeWithText(
                "ab 13 Jahren (oder dem Mindestalter deines Landes); unter 18 nur mit Zustimmung der Eltern",
                substring = true,
            ).performScrollTo()
            .assertIsDisplayed()
        compose.onNodeWithText("sk-ant", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Google", substring = true).assertDoesNotExist()
    }

    @Test
    fun anOpenAiKeyIsCheckedInItsOwnFormat() {
        show(ApiKeyUiState(provider = AiProvider.OPENAI, loading = false))
        field().performTextInput(TEST_KEY.value)
        compose.onNodeWithText("Prüfen und speichern").performClick()
        compose.onNodeWithText("Das sieht nicht wie ein OpenAI-API-Schlüssel aus", substring = true).assertIsDisplayed()

        field().performTextClearance()
        field().performTextInput(TEST_OPENAI_KEY.value)
        compose.onNodeWithText("Prüfen und speichern").performClick()
        assertThat(actions.calls.filter { it.startsWith("verify") }).hasSize(1)
    }

    @Test
    fun anOpenAiAdminKeyIsRefusedWithItsOwnReason() {
        show(ApiKeyUiState(provider = AiProvider.OPENAI, loading = false))
        field().performTextInput("sk-admin-TEST000" + "a".repeat(40))
        compose.onNodeWithText("Prüfen und speichern").performClick()
        compose.onNodeWithText("Admin-Schlüssel nicht verwenden – bitte einen Projekt-Schlüssel anlegen.").assertIsDisplayed()
        assertThat(actions.calls.filter { it.startsWith("verify") }).isEmpty()
    }

    @Test
    fun theOpenAiHowToNamesThePermissionsTheAppNeeds() {
        show(ApiKeyUiState(provider = AiProvider.OPENAI, loading = false))
        compose
            .onNodeWithText("am besten „All“; bei „Restricted“ braucht die App mindestens Lesen für die Modelle", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun aRejectedOpenAiKeyNamesOpenAi() {
        show(ApiKeyUiState(provider = AiProvider.OPENAI, entry = KeyEntry.Failed(EntryError.REJECTED), loading = false))
        compose.onNodeWithText("OpenAI hat diesen Schlüssel abgelehnt", substring = true).assertIsDisplayed()
    }

    @Test
    fun anthropicHasNoGoogleTerms() {
        show(noKey)
        compose.onNodeWithText("Volljährige", substring = true).assertDoesNotExist()
    }

    @Test
    fun whileLoadingTheTitleNamesNoProvider() {
        show(ApiKeyUiState())
        compose.onNodeWithText("API-Schlüssel").assertIsDisplayed()
        compose.onNodeWithText("Anthropic", substring = true).assertDoesNotExist()
    }

    @Test
    fun aGeminiKeyIsCheckedInItsOwnFormat() {
        show(ApiKeyUiState(provider = AiProvider.GEMINI, loading = false))
        field().performTextInput(TEST_KEY.value)
        compose.onNodeWithText("Prüfen und speichern").performClick()
        compose.onNodeWithText("Das sieht nicht wie ein Gemini-API-Schlüssel aus", substring = true).assertIsDisplayed()

        field().performTextClearance()
        field().performTextInput(TEST_GEMINI_KEY.value)
        compose.onNodeWithText("Prüfen und speichern").performClick()
        assertThat(actions.calls.filter { it.startsWith("verify") }).hasSize(1)
    }

    @Test
    fun aRejectedGeminiKeyMentionsTheActivationDelay() {
        show(ApiKeyUiState(provider = AiProvider.GEMINI, entry = KeyEntry.Failed(EntryError.REJECTED), loading = false))
        compose.onNodeWithText("Google hat diesen Schlüssel abgelehnt", substring = true).assertIsDisplayed()
    }

    @Test
    fun aMalformedKeyIsNotChecked() {
        show(noKey)
        field().performTextInput("abc")
        compose.onNodeWithText("Prüfen und speichern").performClick()
        compose.onNodeWithText("Das sieht nicht wie ein Anthropic-API-Schlüssel aus", substring = true).assertIsDisplayed()
        assertThat(actions.calls.filter { it.startsWith("verify") }).isEmpty()
    }

    @Test
    fun keysWithForeignCharactersAreNotChecked() {
        show(noKey)
        field().performTextInput("sk-ant-api03-abc!defghijk")
        compose.onNodeWithText("Prüfen und speichern").performClick()
        compose.onNodeWithText("Das sieht nicht wie ein Anthropic-API-Schlüssel aus", substring = true).assertIsDisplayed()
        assertThat(actions.calls.filter { it.startsWith("verify") }).isEmpty()
    }

    @Test
    fun theFieldTakesAtMost512Characters() {
        show(noKey)
        field().performTextInput("x".repeat(600))
        val text = field().fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertThat(text).hasLength(512)
    }

    @Test
    fun aWellFormedKeyIsCheckedOnceTrimmed() {
        show(noKey)
        field().performTextInput("  ${TEST_KEY.value}\n")
        compose.onNodeWithText("Prüfen und speichern").performClick()
        assertThat(actions.calls).containsExactly("verify AB12")
    }

    @Test
    fun whileVerifyingTheEntryIsLocked() {
        show(noKey.copy(entry = KeyEntry.Verifying))
        compose.onNodeWithText("Schlüssel wird geprüft …").assertIsDisplayed()
        field().assertIsNotEnabled()
        compose.onNodeWithText("Prüfen und speichern").assertIsNotEnabled()
    }

    @Test
    fun aRejectedKeyIsReported() {
        show(noKey.copy(entry = KeyEntry.Failed(EntryError.REJECTED)))
        compose.onNodeWithText("Anthropic hat diesen Schlüssel abgelehnt.").assertIsDisplayed()
        compose.onNodeWithText("Ohne Prüfung speichern").assertDoesNotExist()
    }

    @Test
    fun withoutConnectionTheKeyCanBeSavedUnchecked() {
        var state by mutableStateOf(noKey)
        compose.setThemed { ApiKeyScreen(state, actions, onBack = {}) }
        field().performTextInput(TEST_KEY.value)
        compose.runOnIdle { state = noKey.copy(entry = KeyEntry.Failed(EntryError.NETWORK)) }
        compose.onNodeWithText("Keine Verbindung – der Schlüssel konnte nicht geprüft werden.").assertIsDisplayed()
        compose.onNodeWithText("Erneut versuchen").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Ohne Prüfung speichern").performScrollTo().performClick()
        assertThat(actions.calls).containsExactly("unchecked AB12")
    }

    @Test
    fun serverAndSaveFailuresAreExplained() {
        show(noKey.copy(entry = KeyEntry.Failed(EntryError.SERVER)))
        compose.onNodeWithText("Anthropic ist gerade nicht erreichbar", substring = true).assertIsDisplayed()
    }

    @Test
    fun saveFailure() {
        show(noKey.copy(entry = KeyEntry.Failed(EntryError.SAVE_FAILED)))
        compose.onNodeWithText("Der Schlüssel konnte nicht gespeichert werden", substring = true).assertIsDisplayed()
    }

    @Test
    fun deletingAsksFirst() {
        show(stored)
        compose.onNodeWithText("Hinterlegt, noch nicht geprüft").assertIsDisplayed()
        compose.onNodeWithText("Löschen").performClick()
        compose.onNodeWithText("API-Schlüssel löschen?").assertIsDisplayed()
        // The key goes, a stored copy of a document does not: the dialog says where to discard it.
        compose.onNodeWithText("Dokumentkopie", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").performClick()
        assertThat(actions.calls).isEmpty()

        compose.onNodeWithText("Löschen").performClick()
        compose.onNode(hasText("Löschen") and hasAnyAncestor(isDialog())).performClick()
        assertThat(actions.calls).containsExactly("delete")
    }

    @Test
    fun storedKeyActions() {
        show(stored)
        compose.onNodeWithText("Prüfen").performClick()
        compose.onNodeWithText("Ersetzen").performClick()
        assertThat(actions.calls).containsExactly("verify stored", "replace")
    }

    @Test
    fun replacingShowsTheEntryWithCancel() {
        show(stored.copy(replacing = true))
        field().assertIsDisplayed()
        compose.onNodeWithText("Abbrechen").performScrollTo().performClick()
        assertThat(actions.calls).containsExactly("cancel replace")
    }

    @Test
    fun checkingTheStoredKeyLocksTheActions() {
        show(stored.copy(check = StoredKeyCheck.VERIFYING))
        compose.onNodeWithText("Schlüssel wird geprüft …").assertIsDisplayed()
        compose.onNodeWithText("Prüfen").assertIsNotEnabled()
        compose.onNodeWithText("Ersetzen").assertIsNotEnabled()
        compose.onNodeWithText("Löschen").assertIsNotEnabled()
    }

    @Test
    fun aRejectedStoredKeyCanOnlyBeReplacedOrDeleted() {
        show(stored.copy(check = StoredKeyCheck.INVALID))
        compose.onNodeWithText("Schlüssel wurde abgelehnt").assertIsDisplayed()
        compose.onNodeWithText("Prüfen").assertDoesNotExist()
        compose.onNodeWithText("Ersetzen").assertIsDisplayed()
    }

    @Test
    fun showsHowToGetAKeyCostsAndPrivacy() {
        show(noKey, fontScale = 2f)
        compose.onNodeWithText("Claude Console (platform.claude.com)", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Quelle öffnen · platform.claude.com").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Jede Frage wird über dein Anthropic-Konto abgerechnet", substring = true).performScrollTo()
        compose.onNodeWithText("Es werden keine Kontodaten", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("erst wenn du die Erstellung startest", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun geminiAsksToConfirmTheTermsBeforeAKeyCanBeSaved() {
        var state by mutableStateOf(ApiKeyUiState(provider = AiProvider.GEMINI, loading = false, termsRequired = true))
        val accepting =
            object : ApiKeyActions by actions {
                override fun acceptTerms(accepted: Boolean) {
                    actions.acceptTerms(accepted)
                    state = state.copy(termsAccepted = accepted)
                }
            }
        compose.setThemed { ApiKeyScreen(state, accepting, onBack = {}) }
        field().performTextInput(TEST_GEMINI_KEY.value)
        val box = compose.onNode(hasText(GEMINI_CONSENT, substring = true) and isToggleable())
        box.performScrollTo().assertIsDisplayed().assertIsOff()
        compose.onNodeWithText("Prüfen und speichern").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Nutzungsbedingungen der Gemini API auf aistudio.google.com im Browser öffnen").assertExists()
        compose.onNodeWithText("Nutzungsbedingungen öffnen · aistudio.google.com").assertHasClickAction()

        box.performClick()
        box.assertIsOn()
        compose
            .onNodeWithText("Prüfen und speichern")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertThat(actions.calls).containsExactly("terms true", "verify GE34").inOrder()
    }

    @Test
    fun saveWithoutCheckAlsoNeedsTheTermsConfirmed() {
        var state by mutableStateOf(
            ApiKeyUiState(provider = AiProvider.GEMINI, entry = KeyEntry.Failed(EntryError.NETWORK), loading = false, termsRequired = true),
        )
        compose.setThemed { ApiKeyScreen(state, actions, onBack = {}) }
        field().performTextInput(TEST_GEMINI_KEY.value)
        compose.onNodeWithText("Ohne Prüfung speichern").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Erneut versuchen").assertIsNotEnabled()

        state = state.copy(termsAccepted = true)
        compose.onNodeWithText("Ohne Prüfung speichern").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Erneut versuchen").assertIsEnabled()
    }

    @Test
    fun confirmedTermsAndOtherProvidersShowNoCheckbox() {
        var state by mutableStateOf(ApiKeyUiState(provider = AiProvider.GEMINI, loading = false))
        compose.setThemed { ApiKeyScreen(state, actions, onBack = {}) }
        compose.onNodeWithText(GEMINI_CONSENT, substring = true).assertDoesNotExist()
        state = noKey
        compose.onNodeWithText(GEMINI_CONSENT, substring = true).assertDoesNotExist()
    }

    @Test
    fun messagesAreShownOnceAndStayAfterwards() {
        var state by mutableStateOf(noKey.copy(message = ApiKeyMessage.DELETED))
        val clearing =
            object : ApiKeyActions by actions {
                override fun messageShown() {
                    actions.messageShown()
                    state = state.copy(message = null)
                }
            }
        compose.setThemed { ApiKeyScreen(state, clearing, onBack = {}) }
        compose.onNodeWithText("API-Schlüssel gelöscht").assertIsDisplayed()
        assertThat(actions.calls).containsExactly("message shown")
    }

    @Test
    fun aClearedClipboardIsMentioned() {
        show(stored.copy(message = ApiKeyMessage.CLIPBOARD_CLEARED))
        compose.onNodeWithText("Schlüssel gespeichert. Die Zwischenablage wurde geleert.").assertIsDisplayed()
    }

    @Test
    fun aKeyThatCouldNotBeCheckedIsSavedWithANote() {
        show(stored.copy(provider = AiProvider.OPENAI, message = ApiKeyMessage.CHECK_NOT_ALLOWED))
        compose
            .onNodeWithText("Gespeichert, aber nicht geprüft: Der Schlüssel darf die Modellliste nicht abrufen.", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun theWindowIsSecureOnlyWhileTheScreenIsShown() {
        var showing by mutableStateOf(true)
        compose.setContent {
            DlrgTheme {
                if (showing) ApiKeyScreen(noKey, actions, onBack = {}) else Button(onClick = {}) { Text("other") }
            }
        }
        val flags = { compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE }
        compose.runOnIdle { assertThat(flags()).isNotEqualTo(0) }

        compose.runOnIdle { showing = false }
        compose.runOnIdle { assertThat(flags()).isEqualTo(0) }
    }

    @Test
    fun theKeyboardIsAskedNotToLearnFromTheKey() {
        show(noKey)
        field().performClick()
        val info = EditorInfo()
        compose.runOnIdle { checkNotNull(textEditor(compose.activity.window.decorView)).onCreateInputConnection(info) }
        assertThat(info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING).isNotEqualTo(0)
        assertThat(info.inputType and InputType.TYPE_MASK_VARIATION).isEqualTo(InputType.TYPE_TEXT_VARIATION_PASSWORD)
    }

    /** Android withholds events of a sensitive field from accessibility services that are no accessibility tools. */
    @Test
    fun whatIsTypedIsMarkedSensitiveForAccessibilityServices() {
        show(noKey)
        field().assert(SemanticsMatcher.expectValue(SemanticsProperties.IsSensitiveData, true))
    }

    @Test
    fun theTypedKeyIsLostOnRecreation() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { DlrgTheme { ApiKeyScreen(noKey, actions, onBack = {}) } }
        field().performTextInput(TEST_KEY.value)
        compose.onNodeWithContentDescription("Schlüssel anzeigen").performClick()

        restoration.emulateSavedInstanceStateRestore()

        compose.onAllNodesWithText(TEST_KEY.value, substring = true).fetchSemanticsNodes().let { assertThat(it).isEmpty() }
        compose.onNodeWithText("Prüfen und speichern").assertIsNotEnabled()
    }

    @Test
    fun backLeaves() {
        show(noKey)
        compose.onNodeWithContentDescription("Zurück").performClick()
        assertThat(backs).isEqualTo(1)
    }

    private class RecordingKeyActions : ApiKeyActions {
        val calls = mutableListOf<String>()

        override fun verifyAndSave(key: ApiKey) {
            calls += "verify ${key.suffix}"
        }

        override fun saveUnchecked(key: ApiKey) {
            calls += "unchecked ${key.suffix}"
        }

        override fun verifyStored() {
            calls += "verify stored"
        }

        override fun entryEdited() = Unit

        override fun startReplacing() {
            calls += "replace"
        }

        override fun cancelReplacing() {
            calls += "cancel replace"
        }

        override fun delete() {
            calls += "delete"
        }

        override fun messageShown() {
            calls += "message shown"
        }

        override fun acceptTerms(accepted: Boolean) {
            calls += "terms $accepted"
        }
    }
}
