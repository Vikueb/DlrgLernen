package de.vikueb.dlrglernen.ui.update

import androidx.activity.ComponentDialog
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
class UpdateDialogsTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions =
        object : UpdateActions {
            override fun answer(check: Boolean) {
                calls += "answer $check"
            }

            override fun postpone() {
                calls += "postpone"
            }

            override fun notNow(version: ReleaseVersion) {
                calls += "not now $version"
            }
        }

    // Back goes to the dialog's own window and dispatcher.
    private fun pressBack() =
        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }

    private fun show(prompt: UpdatePrompt?) =
        compose.setThemed {
            val uriHandler =
                object : UriHandler {
                    override fun openUri(uri: String) {
                        calls += "open $uri"
                    }
                }
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                UpdateDialogs(prompt, installed = ReleaseVersion(0, 3, 0), actions, onOpenGuide = { calls += "guide" })
            }
        }

    @Test
    fun noPromptNoDialog() {
        show(UpdatePrompt.None)
        compose.onNode(isDialog()).assertDoesNotExist()
    }

    @Test
    fun theQuestionNamesWhatGitHubSeesAndTakesTheAnswer() {
        show(UpdatePrompt.AskToCheck)
        compose.onNodeWithText("GitHub sieht dabei deine IP-Adresse", substring = true).assertIsDisplayed()

        compose.onNodeWithText("Ja, suchen").performClick()

        assertThat(calls).containsExactly("answer true")
    }

    @Test
    fun noIsAnAnswerToo() {
        show(UpdatePrompt.AskToCheck)

        compose.onNodeWithText("Nein").performClick()

        assertThat(calls).containsExactly("answer false")
    }

    @Test
    fun closingTheQuestionPostponesIt() {
        show(UpdatePrompt.AskToCheck)

        pressBack()

        assertThat(calls).containsExactly("postpone")
    }

    @Test
    fun theOfferOpensTheReleasePageAndDoesNotAskAgain() {
        show(UpdatePrompt.Offer(ReleaseVersion(0, 4, 0)))
        compose.onNodeWithText("Version 0.4.0 ist erschienen (installiert: 0.3.0)", substring = true).assertIsDisplayed()

        compose.onNodeWithText("Aktualisieren").performClick()

        assertThat(calls).containsExactly("open https://github.com/Vikueb/DlrgLernen/releases/tag/v0.4.0", "not now 0.4.0").inOrder()
    }

    @Test
    fun theOfferLeadsToTheGuideAndComesAgain() {
        show(UpdatePrompt.Offer(ReleaseVersion(0, 4, 0)))

        compose.onNodeWithText("So installierst du ein Update").performClick()

        assertThat(calls).containsExactly("postpone", "guide").inOrder()
    }

    @Test
    fun notNowPutsTheVersionOff() {
        show(UpdatePrompt.Offer(ReleaseVersion(0, 4, 0)))

        compose.onNodeWithText("Nicht jetzt").performClick()

        assertThat(calls).containsExactly("not now 0.4.0")
    }

    @Test
    fun closingTheOfferPostponesIt() {
        show(UpdatePrompt.Offer(ReleaseVersion(0, 4, 0)))

        pressBack()

        assertThat(calls).containsExactly("postpone")
    }
}
