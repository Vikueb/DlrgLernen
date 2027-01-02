package de.vikueb.dlrglernen.ui.tutorial

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.update.UpdateCheck
import de.vikueb.dlrglernen.ui.DlrgLernenRoot
import de.vikueb.dlrglernen.ui.FakeScreens
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The tutorial over the app's real navigation; the screens are fakes that mark the same targets. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h1000dp")
class TutorialFlowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var state by mutableStateOf<TutorialState>(TutorialState.Showing(TutorialStop.WELCOME))
    private val showing get() = state as TutorialState.Showing
    private val actions =
        object : TutorialActions {
            override fun show(stop: TutorialStop) {
                state = (state as? TutorialState.Showing)?.copy(stop = stop) ?: TutorialState.Showing(stop)
            }

            override fun finish() {
                state = TutorialState.Hidden
            }

            override fun answerUpdateCheck(check: Boolean) {
                state = showing.copy(updateCheck = if (check) UpdateCheck.ON else UpdateCheck.OFF)
            }
        }

    private fun show(
        stop: TutorialStop? = TutorialStop.WELCOME,
        hasDecks: Boolean = false,
        fontScale: Float = 1f,
    ) {
        state = stop?.let { TutorialState.Showing(it, hasDecks) } ?: TutorialState.Hidden
        compose.setThemed(fontScale) { DlrgLernenRoot(FakeScreens, tutorial = state, tutorialActions = actions) }
        settle()
    }

    /** Lets the delays for a missing target and a wrong tab pass. */
    private fun settle() {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun click(text: String) {
        compose.onNodeWithText(text).performClick()
        settle()
    }

    private fun assertShown(text: String) = compose.onNodeWithText(text, substring = true).assertIsDisplayed()

    private fun assertAbsent(text: String) = compose.onNodeWithText(text).assertDoesNotExist()

    @Test
    fun theHighlightedPartsLeadThroughTheWholeApp() {
        show()
        assertShown("Willkommen bei DLRG Lernen")
        click("Weiter")

        click("Einstellungen")
        assertShown("Es gibt zwei Wege")
        click("Weiter")
        click("open key")
        assertShown("api key screen")
        assertShown("Geh zurück, um im Tutorial weiterzumachen.")
        click("back")

        assertShown("decks screen")
        assertShown("Tippe oben auf das umrandete „+“.")
        click("import file")
        assertShown("importing content://docs/1")
        state = showing.copy(hasDecks = true)
        click("import done")
        assertShown("Dein Deck ist gespeichert.")
        click("Weiter")

        click("study san-a")
        assertShown("studying san-a")
        assertShown("Überlege dir die Antwort")
        click("reveal")
        assertShown("Hast du es gewusst?")
        assertShown("Aus Versehen aufgedeckt? Wische nach unten")
        click("turn back")
        assertShown("Überlege dir die Antwort")
        assertThat(showing.stop).isEqualTo(TutorialStop.STUDY)
        click("reveal")
        assertShown("Hast du es gewusst?")
        click("answer")

        assertShown("decks screen")
        assertThat(showing.stop).isEqualTo(TutorialStop.OPTIONS)
        // The fake list has no „Lernoptionen“, like a list without decks.
        click("Weiter")
        click("Statistik")
        assertShown("stats screen")
        assertShown("wie viele Tage in Folge")
        click("Weiter")

        assertShown("settings screen")
        assertShown("Immer aktuell")
        click("Ja, suchen")
        assertThat(showing.updateCheck).isEqualTo(UpdateCheck.ON)
        assertAbsent("Ja, suchen")
        click("Weiter")

        click("open update guide")
        assertShown("update guide")
        click("back")
        assertShown("Das Tutorial findest du jederzeit hier wieder.")
        click("Fertig")

        assertThat(state).isEqualTo(TutorialState.Hidden)
        assertShown("decks screen")
        compose.onNodeWithText("Decks").assertIsSelected()
    }

    @Test
    fun nextAndBackAloneLeadThroughEveryStop() {
        show()
        assertAbsent("Zurück")
        val seen = mutableListOf<Pair<TutorialStop, String>>()
        val screens = listOf("decks screen", "stats screen", "settings screen")

        fun look() {
            val screen = screens.single { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }
            seen += showing.stop to screen
        }
        look()
        while (showing.stop != TutorialStop.FINISH) {
            click("Weiter")
            look()
        }
        // Everything but studying, which needs a card; „Weiter“ opens the tab where the learner did not.
        assertThat(seen.map { it.first }.distinct()).isEqualTo(TutorialStop.entries - TutorialStop.STUDY)
        assertThat(seen).containsAtLeast(TutorialStop.AI to "settings screen", TutorialStop.STATS to "stats screen").inOrder()

        val back = mutableListOf(showing.stop)
        while (showing.stop != TutorialStop.WELCOME) {
            click("Zurück")
            back += showing.stop
            look()
            // Not a stop's first half, where its tab still has to be opened.
            assertThat(seen.last().second).isEqualTo(screens[listOf("DECKS", "STATS", "SETTINGS").indexOf(showing.stop.tab.name)])
        }
        assertThat(back).isEqualTo((TutorialStop.entries - TutorialStop.STUDY).reversed())
    }

    @Test
    fun backFromTheCardLeadsToTheDecksAndTheCardCanBeTriedAgain() {
        show(TutorialStop.LEARN)
        click("study san-a")
        click("reveal")
        assertShown("Hast du es gewusst?")
        click("Zurück")
        assertShown("decks screen")
        assertThat(showing.stop).isEqualTo(TutorialStop.LEARN)

        click("study san-a")

        assertThat(showing.stop).isEqualTo(TutorialStop.STUDY)
        assertShown("Überlege dir die Antwort")
        click("Weiter")
        assertShown("decks screen")
        assertThat(showing.stop).isEqualTo(TutorialStop.OPTIONS)
    }

    @Test
    fun nothingButTheHighlightedPartReacts() {
        show(TutorialStop.ADD_DECK)
        listOf("discover", "study san-a", "exam", "Statistik", "Einstellungen").forEach(::click)
        assertShown("decks screen")
        assertThat(showing.stop).isEqualTo(TutorialStop.ADD_DECK)
        click("import file")
        assertShown("importing content://docs/1")
    }

    @Test
    fun afterTheTutorialEverythingReactsAgain() {
        show(TutorialStop.ADD_DECK)
        click("Tutorial überspringen")
        assertShown("Einstellungen → Über die App → „Tutorial ansehen“")
        click("Weiter ansehen")
        assertThat(showing.stop).isEqualTo(TutorialStop.ADD_DECK)
        click("Tutorial überspringen")
        click("Überspringen")
        assertThat(state).isEqualTo(TutorialState.Hidden)
        assertAbsent("Tutorial überspringen")

        click("discover")

        assertShown("catalog screen")
    }

    @Test
    fun theBackGestureAsksInsteadOfLeavingTheStop() {
        show(TutorialStop.UPDATES)
        assertShown("settings screen")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertShown("Tutorial überspringen?")
        assertShown("settings screen")
    }

    @Test
    fun withoutAFileTheCancelledPickerLeavesTheStop() {
        show(TutorialStop.ADD_DECK)
        click("import file")
        click("back")
        assertThat(showing.stop).isEqualTo(TutorialStop.ADD_DECK)
    }

    @Test
    fun theFinalStopIsShownButItsButtonDoesNotStartOver() {
        show(TutorialStop.FINISH)
        click("start tutorial")
        assertThat(showing.stop).isEqualTo(TutorialStop.FINISH)
    }

    @Test
    fun theTrialCardStandsInForADeck() {
        show(TutorialStop.STUDY)
        // Not on a card any more (restarted app): back to the way there.
        assertThat(showing.stop).isEqualTo(TutorialStop.LEARN)
    }

    @Test
    fun theSettingsStartItAgainAtTheDecks() {
        show(stop = null)
        click("Einstellungen")
        click("start tutorial")
        assertShown("Willkommen bei DLRG Lernen")
        assertShown("decks screen")
    }

    @Test
    fun theSettingsOpenTheUpdateGuide() {
        show(stop = null)
        click("Einstellungen")
        click("open update guide")
        assertShown("update guide")
        click("back")
        assertShown("settings screen")
    }

    @Test
    fun withLargeFontsEverythingStaysReachable() {
        show(TutorialStop.UPDATES, fontScale = 2f)
        assertShown("Tutorial überspringen")
        assertShown("Weiter")
        compose.onNodeWithText("Nein").performScrollTo().performClick()
        assertThat(showing.updateCheck).isEqualTo(UpdateCheck.OFF)
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land")
    fun inLandscapeTheRailIsHighlightedToo() {
        show(TutorialStop.AI)
        assertShown("Tutorial überspringen")
        click("Einstellungen")
        assertShown("settings screen")
        assertShown("Weiter")
    }
}
