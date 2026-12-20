package de.vikueb.dlrglernen.ui.stats

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.stats.summarizeStats
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class StatsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val berlin = ZoneId.of("Europe/Berlin")

    // A Sunday.
    private val now = at("2026-12-20T15:00")
    private var toDecks = 0
    private var retries = 0

    private fun at(local: String): Instant = LocalDateTime.parse(local).atZone(berlin).toInstant()

    private fun log(
        local: String,
        rating: Rating = Rating.GOOD,
        new: Boolean = false,
    ) = ReviewLog(rating, at(local), if (new) null else ReviewState.Phase.REVIEW, null, null)

    private fun due(local: String) = ReviewState(ReviewState.Phase.REVIEW, 3.0, 5.0, at(local), now, 1, 0, 0)

    private fun content(
        logs: List<ReviewLog>,
        schedules: List<ReviewState> = emptyList(),
    ) = StatsUiState.Content(summarizeStats(logs, schedules, logs.map { it.reviewedAt.atZone(berlin).toLocalDate() }.toSet(), now, berlin))

    private fun show(
        state: StatsUiState,
        fontScale: Float = 1f,
    ) = compose.setThemed(fontScale) { StatsScreen(state, onGoToDecks = { toDecks++ }, onRetry = { retries++ }) }

    private val today =
        listOf(
            log("2026-12-20T08:00", new = true),
            log("2026-12-20T08:01", new = true),
            log("2026-12-20T09:00", Rating.AGAIN),
            log("2026-12-20T10:00"),
            log("2026-12-20T11:00"),
        )

    @Test
    fun todayShowsReviewedNewAndKnownShare() {
        show(content(today + log("2026-12-14T10:00")))
        compose.onNode(hasText("5") and hasText("Wiederholt")).assertIsDisplayed()
        compose.onNode(hasText("2") and hasText("Davon neu")).assertIsDisplayed()
        compose.onNode(hasText("80 %") and hasText("Gewusst")).assertIsDisplayed()
        compose.onNodeWithText("1 Tag in Folge").assertIsDisplayed()
        compose.onNodeWithText("Lerne heute, um sie fortzusetzen.").assertDoesNotExist()
    }

    @Test
    fun withoutReviewsTodayKnownShareIsADash() {
        show(content(listOf(log("2026-12-19T10:00"), log("2026-12-18T10:00"))))
        compose.onNode(hasText("–") and hasText("Gewusst")).assertIsDisplayed()
        compose.onNodeWithText("2 Tage in Folge").assertIsDisplayed()
        compose.onNodeWithText("Lerne heute, um sie fortzusetzen.").assertIsDisplayed()
    }

    @Test
    fun withoutStreakSaysSo() {
        show(content(listOf(log("2026-12-10T10:00"))))
        compose.onNodeWithText("Noch keine Serie").assertIsDisplayed()
    }

    @Test
    fun chartDescribesTheWeekAndSwitchesToThirtyDays() {
        show(content(today + log("2026-12-14T10:00") + log("2026-11-25T10:00")))
        compose
            .onNodeWithContentDescription(
                "Wiederholungen der letzten 7 Tage: Montag 1, Dienstag 0, Mittwoch 0, Donnerstag 0, Freitag 0, Samstag 0, Sonntag (heute) 5",
            ).performScrollTo()
            .assertIsDisplayed()

        compose.onNodeWithText("30 Tage").performScrollTo().performClick()
        compose
            .onNodeWithContentDescription("Wiederholungen der letzten 30 Tage: insgesamt 7, höchstens 5 an einem Tag")
            .assertExists()
        compose.onNodeWithContentDescription("Wiederholungen der letzten 7 Tage", substring = true).assertDoesNotExist()
    }

    @Test
    fun forecastListsSevenDaysStartingTodayWithOverdueCards() {
        show(content(today, listOf(due("2026-12-01T10:00"), due("2026-12-20T20:00"), due("2026-12-22T10:00"))))
        compose.onNode(hasText("Heute") and hasText("2")).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Morgen") and hasText("0")).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Di, 22.12.") and hasText("1")).performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Sa, 26.12.") and hasText("0")).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("So, 27.12.").assertDoesNotExist()
    }

    @Test
    fun emptyStatisticsLeadToTheDecks() {
        show(StatsUiState.Empty)
        compose.onNodeWithText("Noch keine Statistik").assertIsDisplayed()
        compose.onNodeWithText("Sobald du Karten lernst, siehst du hier deinen Verlauf.").assertIsDisplayed()
        compose.onNodeWithText("Zu den Decks").performClick()
        assertThat(toDecks).isEqualTo(1)
    }

    @Test
    fun loadingState() {
        show(StatsUiState.Loading)
        compose.onNodeWithText("Statistik wird geladen …").assertIsDisplayed()
    }

    @Test
    fun errorStateOffersARetry() {
        show(StatsUiState.LoadFailed)
        compose.onNodeWithText("Statistik konnte nicht geladen werden").assertIsDisplayed()
        compose.onNodeWithText("Erneut versuchen").performClick()
        assertThat(retries).isEqualTo(1)
    }

    @Test
    fun doubleFontSizeStacksTheFiguresAndReachesTheForecast() {
        show(content(today), fontScale = 2f)
        val reviewed = compose.onNode(hasText("5") and hasText("Wiederholt")).fetchSemanticsNode().boundsInRoot
        val new = compose.onNode(hasText("2") and hasText("Davon neu")).fetchSemanticsNode().boundsInRoot
        assertThat(new.top).isGreaterThan(reviewed.top)
        compose.onNode(hasText("Sa, 26.12.")).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun figuresStackFromFontScaleOnePointThree() {
        show(content(today), fontScale = 1.3f)
        assertThat(newIsBelowReviewed()).isTrue()
    }

    @Test
    fun figuresSitSideBySideBelowFontScaleOnePointThree() {
        show(content(today), fontScale = 1.2f)
        assertThat(newIsBelowReviewed()).isFalse()
    }

    private fun newIsBelowReviewed(): Boolean {
        val reviewed = compose.onNode(hasText("5") and hasText("Wiederholt")).fetchSemanticsNode().boundsInRoot
        val new = compose.onNode(hasText("2") and hasText("Davon neu")).fetchSemanticsNode().boundsInRoot
        return new.top > reviewed.top
    }

    @Test
    fun doubleFontSizeEmptyStillShowsTheAction() {
        show(StatsUiState.Empty, fontScale = 2f)
        compose.onNodeWithText("Zu den Decks").performScrollTo().assertIsDisplayed()
    }
}
