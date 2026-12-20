package de.vikueb.dlrglernen.ui.settings

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import de.vikueb.dlrglernen.ui.setThemed
import de.vikueb.dlrglernen.ui.stats.StatsScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsTheSectionsAsHeadingsTheVersionAndTheDisclaimer() {
        compose.setThemed(fontScale = 2f) { SettingsScreen("1.2.3") }
        listOf("AI-Assistent", "Darstellung", "Über die App").forEach {
            compose.onNodeWithText(it).performScrollTo().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        }
        compose.onNodeWithText("1.2.3", substring = true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("DLRG Lernen ist eine Lernhilfe", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun statisticsArePlannedForALaterVersion() {
        compose.setThemed { StatsScreen() }
        compose.onNodeWithText("Statistik folgt").assertIsDisplayed()
    }
}
