package de.vikueb.dlrglernen.ui.update

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.domain.update.UpdateCheck
import de.vikueb.dlrglernen.testing.FakeAppUpdates
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UpdateGuideTest {
    private val main = MainDispatcherRule()
    private val compose = createComposeRule()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(main).around(compose)

    private val installed = ReleaseVersion(0, 5, 1)

    @Test
    fun theStepsAndHelpAreAllThereAndTheButtonOpensTheDownloadPage() {
        val opened = mutableListOf<String>()
        val uriHandler =
            object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            }
        compose.setThemed(2f) {
            CompositionLocalProvider(LocalUriHandler provides uriHandler) { UpdateGuideScreen("https://example.org/releases", onBack = {}) }
        }
        compose.onNodeWithText("Lösche die alte App nicht").performScrollTo().assertIsDisplayed()
        listOf(
            "1. Download-Seite öffnen",
            "2. Datei herunterladen",
            "3. Datei öffnen",
            "4. Installation erlauben",
            "5. Aktualisieren",
            "6. Erlaubnis wieder ausschalten",
            "„App nicht installiert“",
        ).forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }

        compose.onNodeWithText("Zur Download-Seite").performScrollTo().performClick()

        assertThat(opened).containsExactly("https://example.org/releases")
    }

    @Test
    fun aKnownNewerReleaseOpensDirectlyOtherwiseTheListOfReleases() {
        val updates = FakeAppUpdates(UpdateCheck.ON)
        val viewModel = UpdateGuideViewModel(updates, installed)
        assertThat(viewModel.downloadPage.value).isEqualTo("https://github.com/Vikueb/DlrgLernen/releases")

        updates.latest.value = ReleaseVersion(0, 6, 0)

        assertThat(viewModel.downloadPage.value).isEqualTo("https://github.com/Vikueb/DlrgLernen/releases/tag/v0.6.0")
    }
}
