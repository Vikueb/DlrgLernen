package de.vikueb.dlrglernen.screenshots

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.checkRoboAccessibility
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityViewCheckException
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.theme.DlrgTheme
import de.vikueb.dlrglernen.ui.theme.Spacing
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The gate itself: [AccessibilityChecks] fails on a real finding and lets the known false positive pass. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccessibilityChecksTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun anUnlabeledIconButtonFails() {
        compose.setContent {
            DlrgTheme { IconButton(onClick = {}) { Icon(painterResource(R.drawable.ic_add), contentDescription = null) } }
        }
        val failure =
            assertThrows(AccessibilityViewCheckException::class.java) { compose.onRoot().checkRoboAccessibility(AccessibilityChecks) }
        assertThat(failure).hasMessageThat().contains("SpeakableTextPresentCheck")
    }

    @Test
    fun anOutlinedTextFieldPassesInBothThemes() {
        var dark by mutableStateOf(false)
        compose.setContent {
            DlrgTheme(darkTheme = dark) {
                Surface { OutlinedTextField("Skript Rettungsschwimmen", {}, Modifier.padding(Spacing.l), label = { Text("Titel") }) }
            }
        }
        listOf(false, true).forEach {
            dark = it
            compose.onRoot().checkRoboAccessibility(AccessibilityChecks)
        }
    }
}
