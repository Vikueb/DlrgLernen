package de.vikueb.dlrglernen.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import de.vikueb.dlrglernen.ui.theme.DlrgTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DlrgLernenRootTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsAppNameInLightTheme() = assertAppNameShown(darkTheme = false)

    @Test
    fun showsAppNameInDarkTheme() = assertAppNameShown(darkTheme = true)

    private fun assertAppNameShown(darkTheme: Boolean) {
        compose.setContent { DlrgTheme(darkTheme = darkTheme) { DlrgLernenRoot() } }
        compose.onNodeWithText("DLRG Lernen").assertIsDisplayed()
    }
}
