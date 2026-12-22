package de.vikueb.dlrglernen.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.ContentFlag.Severity
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.SourceLink
import de.vikueb.dlrglernen.ui.format.Interval
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowToast

@RunWith(RobolectricTestRunner::class)
class ComponentsTest {
    @get:Rule
    val compose = createComposeRule()

    private val intervals =
        mapOf(
            Rating.AGAIN to Interval.LessThanMinute,
            Rating.HARD to Interval.Minutes(10),
            Rating.GOOD to Interval.Days(3),
            Rating.EASY to Interval.Months(2),
        )

    @Test
    fun progressBarReportsItsProgressAndDescription() {
        compose.setThemed { ProgressBar(0.25f, description = "1 von 4 Karten") }

        compose
            .onNode(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(0.25f, 0f..1f)))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "1 von 4 Karten"))
    }

    @Test
    fun ratingBarShowsIntervalsWithSpelledOutDescriptions() {
        val rated = mutableListOf<Rating>()
        compose.setThemed { RatingBar(intervals, enabled = true, onRate = { rated += it }) }

        listOf("< 1 min", "10 min", "3 T.", "2 Mon.").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithContentDescription("Nochmal, nächste Wiederholung in weniger als einer Minute").assertIsEnabled()
        compose.onNodeWithContentDescription("Schwer, nächste Wiederholung in 10 Minuten").assertHeightIsAtLeast(56.dp)
        compose.onNodeWithContentDescription("Einfach, nächste Wiederholung in 2 Monaten").assertIsDisplayed()
        compose.onNodeWithContentDescription("Gut, nächste Wiederholung in 3 Tagen").performClick()
        assertThat(rated).containsExactly(Rating.GOOD)
    }

    @Test
    fun ratingBarIsDisabledWhileSaving() {
        compose.setThemed { RatingBar(intervals, enabled = false, onRate = {}) }
        listOf("Nochmal", "Schwer", "Gut", "Einfach").forEach {
            compose.onNodeWithContentDescription(it, substring = true).assertIsNotEnabled()
        }
    }

    @Test
    fun ratingBarIsOneRowOnA360DpPhoneAndAGridBelow() {
        var width by mutableStateOf(328.dp) // 360 dp minus the screen margins
        compose.setThemed { Box(Modifier.width(width)) { RatingBar(intervals, enabled = true, onRate = {}) } }
        assertThat(top("Einfach")).isEqualTo(top("Nochmal"))

        width = 300.dp
        assertThat(top("Einfach")).isGreaterThan(top("Nochmal"))
    }

    private fun top(text: String) =
        compose
            .onNodeWithText(text)
            .fetchSemanticsNode()
            .boundsInRoot.top

    @Test
    fun contentPaddingCentresTheContentOnWideScreens() {
        assertThat(contentPadding(360.dp)).isEqualTo(16.dp)
        assertThat(contentPadding(1000.dp)).isEqualTo(216.dp)
    }

    @Test
    fun ratingBarStillShowsAllButtonsWithDoubleFontSize() {
        compose.setThemed(fontScale = 2f) { RatingBar(intervals, enabled = true, onRate = {}) }
        listOf("Nochmal", "Schwer", "Gut", "Einfach").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    fun flipCardRevealsTheAnswerBelowTheQuestionAndIsThenNoLongerClickable() {
        var revealed = false
        compose.setThemed { FlipCard("Was ist 112?", "Notruf", revealed, onReveal = { revealed = true }) }
        compose.onNodeWithText("Notruf").assertDoesNotExist()

        compose.onNodeWithText("Was ist 112?").assertHasClickAction()
        compose.onNodeWithText("Was ist 112?").performClick()
        assertThat(revealed).isTrue()
    }

    @Test
    fun flipCardContentIsAPersistentLiveRegion() {
        var revealed by mutableStateOf(false)
        compose.setThemed(reducedMotion = true) { FlipCard("Was ist 112?", "Notruf", revealed, onReveal = {}) }
        val liveRegion = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)
        compose.onNode(liveRegion and hasAnyDescendant(hasText("Was ist 112?")), useUnmergedTree = true).assertExists()

        revealed = true
        compose.onNode(liveRegion and hasAnyDescendant(hasText("Notruf")), useUnmergedTree = true).assertExists()
    }

    @Test
    fun revealedFlipCardShowsQuestionAndAnswer() {
        compose.setThemed { FlipCard("Was ist 112?", "Notruf", revealed = true, onReveal = {}) }
        compose.onNodeWithText("Notruf").assertIsDisplayed()
        compose.onNodeWithText("Was ist 112?").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("Antwort").assertIsDisplayed()
    }

    @Test
    fun withReducedMotionTheAnswerAppearsInTheNextFrame() = assertAnswerAfterOneFrame(reducedMotion = true, visible = true)

    @Test
    fun withoutReducedMotionTheAnswerAppearsOnlyHalfwayThroughTheTurn() =
        assertAnswerAfterOneFrame(reducedMotion = false, visible = false)

    private fun assertAnswerAfterOneFrame(
        reducedMotion: Boolean,
        visible: Boolean,
    ) {
        var revealed by mutableStateOf(false)
        compose.setThemed(reducedMotion = reducedMotion) { FlipCard("Frage?", "Sofort", revealed, onReveal = { revealed = true }) }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Frage?").performClick()
        compose.mainClock.advanceTimeByFrame()
        val answer = compose.onNodeWithText("Sofort")
        if (visible) answer.assertExists() else answer.assertDoesNotExist()
    }

    @Test
    fun contentFlagsShowTitleBySeverityWarningsFirst() {
        compose.setThemed {
            ContentFlagBanners(
                listOf(
                    ContentFlag(Severity.INFO, "KI-Notiz", Provenance.AI),
                    ContentFlag(Severity.WARNING, "Leitlinie geändert", Provenance.AI, reference = "ERC 2025"),
                ),
            )
        }
        compose.onNodeWithText("Hinweis").assertIsDisplayed()
        compose.onNodeWithText("AI-Hinweis", substring = true).assertDoesNotExist()
        compose.onAllNodesWithText("Automatisch erstellt – bitte mit aktuellen Leitlinien prüfen.").assertCountEquals(2)
        compose.onNodeWithText("Wichtiger Hinweis").assertIsDisplayed()
        compose.onNodeWithText("Quelle: ERC 2025").assertIsDisplayed()
        val titles = compose.onAllNodesWithText("Hinweis", substring = true).fetchSemanticsNodes()
        assertThat(titles.first().config[SemanticsProperties.Text].joinToString()).contains("Wichtiger Hinweis")
    }

    @Test
    fun contentFlagLinksOpenTheirUrlAndNameTheHost() {
        val opened = mutableListOf<String>()
        setFlagWithLinks(
            object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            },
        )

        compose.onNodeWithText("Quelle öffnen · www.erc.edu").assertIsDisplayed()
        compose
            .onNodeWithContentDescription("Quelle auf doi.org im Browser öffnen")
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertThat(opened).containsExactly("https://doi.org/10.1016/j.resuscitation.2025.110752")
    }

    @Test
    fun contentFlagLinkWithoutBrowserShowsAHint() {
        setFlagWithLinks(
            object : UriHandler {
                override fun openUri(uri: String) = throw IllegalArgumentException("Can't open $uri.")
            },
        )

        compose.onNodeWithContentDescription("Quelle auf doi.org im Browser öffnen").performClick()

        assertThat(ShadowToast.getTextOfLatestToast()).isEqualTo("Kein Browser zum Öffnen des Links gefunden.")
    }

    @Test
    fun aiFlagWithVerifiedLinksIsNotMarkedAsUnchecked() {
        compose.setThemed {
            ContentFlagBanners(
                listOf(ContentFlag(Severity.WARNING, "Neu", Provenance.AI, links = listOf(SourceLink("https://www.erc.edu/")))),
            )
        }
        compose.onNodeWithText("Wichtiger Hinweis").assertIsDisplayed()
        compose.onNodeWithText("Automatisch erstellt", substring = true).assertDoesNotExist()
    }

    private fun setFlagWithLinks(uriHandler: UriHandler) {
        val links =
            listOf(
                SourceLink("https://doi.org/10.1016/j.resuscitation.2025.110752"),
                SourceLink("https://www.erc.edu/science-research/guidelines"),
            )
        compose.setThemed {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) {
                ContentFlagBanners(listOf(ContentFlag(Severity.WARNING, "Neu", Provenance.AUTHOR, "ERC 2025", links)))
            }
        }
    }

    @Test
    fun errorStateAnnouncesItselfAndOffersItsAction() {
        var clicked = false
        compose.setThemed { ErrorState("Fehler", body = "Details", action = StateAction("Zurück") { clicked = true }) }
        compose
            .onNodeWithText("Fehler")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithText("Zurück").performClick()
        assertThat(clicked).isTrue()
    }
}
