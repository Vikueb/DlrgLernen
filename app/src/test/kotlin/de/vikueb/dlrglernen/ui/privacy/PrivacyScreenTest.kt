package de.vikueb.dlrglernen.ui.privacy

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PrivacyScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var back = 0

    private fun show(
        text: String?,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) { PrivacyScreen(text, onBack = { back++ }) }

    @Test
    fun rendersHeadingsTextAndEachLinkAsAButtonBelowItsParagraph() {
        show(
            """
            # Datenschutzhinweise

            Stand: 23.12.2026

            ## Anthropic

            Es gilt die [Datenschutzerklärung von Anthropic](https://www.anthropic.com/legal/privacy).

            - **Kein Tracking.** Keine Werbung.
            """.trimIndent(),
            fontScale = 2f,
        )

        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        compose.onNodeWithText("Datenschutzhinweise").assert(heading)
        compose.onNodeWithText("Anthropic").assert(heading)
        compose.onNodeWithText("Es gilt die Datenschutzerklärung von Anthropic.").assertIsDisplayed()
        compose
            .onNodeWithText("Datenschutzerklärung von Anthropic · www.anthropic.com")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasClickAction()
        compose
            .onNodeWithContentDescription("Datenschutzerklärung von Anthropic auf www.anthropic.com im Browser öffnen")
            .assertExists()
        compose.onNodeWithText("Kein Tracking. Keine Werbung.", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun backLeavesTheScreen() {
        show("Text")
        compose.onNodeWithContentDescription("Zurück").performClick()
        assertThat(back).isEqualTo(1)
    }

    @Test
    fun whileLoadingOnlyTheTitleShows() {
        show(null)
        compose.onNodeWithText("Datenschutz").assertIsDisplayed()
    }

    @Test
    fun theBundledNoticeIsTheOneFromTheDocs() {
        val text = readPrivacyNotice(ApplicationProvider.getApplicationContext<Context>())
        assertThat(text).startsWith("# Datenschutzhinweise für DLRG Lernen")
        assertThat(text).contains("Stand: ")
    }
}
