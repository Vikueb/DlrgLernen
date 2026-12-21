package de.vikueb.dlrglernen.ui.components

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SecureWindowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var showing by mutableStateOf(true)

    private fun decor(): View = compose.activity.window.decorView

    /** Composes [SecureWindow], checks [whileShown], removes it again and checks [afterwards]. */
    private fun showThenLeave(
        whileShown: () -> Unit,
        afterwards: () -> Unit,
    ) {
        compose.setContent { if (showing) SecureWindow() }
        compose.runOnIdle(whileShown)
        compose.runOnIdle { showing = false }
        compose.runOnIdle(afterwards)
    }

    @Test
    @Config(sdk = [34])
    fun onlyAccessibilityToolsMayReadTheScreenWhileShown() {
        showThenLeave(
            whileShown = { assertThat(decor().isAccessibilityDataSensitive).isTrue() },
            afterwards = { assertThat(decor().isAccessibilityDataSensitive).isFalse() },
        )
    }

    @Test
    @Config(sdk = [30])
    fun beforeAndroid12TouchesThroughOverlaysAreDroppedWhileShown() {
        showThenLeave(
            whileShown = { assertThat(decor().filterTouchesWhenObscured).isTrue() },
            afterwards = { assertThat(decor().filterTouchesWhenObscured).isFalse() },
        )
    }

    @Test
    @Config(sdk = [31])
    fun fromAndroid12TheSystemBlocksOverlayTouchesSoScreenFiltersKeepWorking() {
        showThenLeave(
            whileShown = { assertThat(decor().filterTouchesWhenObscured).isFalse() },
            afterwards = { assertThat(decor().filterTouchesWhenObscured).isFalse() },
        )
    }

    @Test
    fun autofillIgnoresTheScreenWhileShown() {
        val before = decor().importantForAutofill
        showThenLeave(
            whileShown = {
                assertThat(decor().importantForAutofill).isEqualTo(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS)
            },
            afterwards = { assertThat(decor().importantForAutofill).isEqualTo(before) },
        )
    }
}
