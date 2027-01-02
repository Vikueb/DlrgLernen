package de.vikueb.dlrglernen.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h640dp")
class SwipeToRevealTest {
    @get:Rule
    val compose = createComposeRule()

    private var reveals = 0
    private var hides = 0

    private fun show(
        enabled: Boolean = true,
        height: Dp = 200.dp,
        canHide: Boolean = false,
    ) = compose.setThemed {
        SwipeToReveal(
            "Antwort zeigen",
            enabled,
            { reveals++ },
            Modifier.fillMaxSize().testTag("area"),
            hiding = SwipeBack("Frage zeigen", canHide) { hides++ },
        ) { lifted ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(lifted)) {
                Box(Modifier.fillMaxWidth().height(height).testTag("card"))
            }
        }
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag("area").performTouchInput(block)
        compose.waitForIdle()
    }

    private fun TouchInjectionScope.drag(
        up: Dp,
        right: Dp = 0.dp,
    ) = repeat(20) { moveBy(Offset(right.toPx() / 20, -up.toPx() / 20)) }

    private fun swipeUp(distance: Dp) =
        touch {
            down(Offset(centerX, bottom - 20.dp.toPx()))
            drag(distance)
            up()
        }

    private fun cardTop() =
        compose
            .onNodeWithTag("card")
            .fetchSemanticsNode()
            .positionInRoot.y

    @Test
    fun swipingUpRevealsOnceTheFingerIsLifted() {
        show()
        touch {
            down(center)
            drag(160.dp)
        }
        assertThat(reveals).isEqualTo(0)
        assertThat(cardTop()).isLessThan(0f)
        touch { up() }
        assertThat(reveals).isEqualTo(1)
        assertThat(cardTop()).isEqualTo(0f)
    }

    @Test
    fun aShortOrTakenBackSwipeDoesNotCount() {
        show()
        swipeUp(70.dp)
        touch {
            down(center)
            drag(160.dp)
            drag((-120).dp)
            up()
        }
        assertThat(reveals).isEqualTo(0)
        assertThat(cardTop()).isEqualTo(0f)
    }

    @Test
    fun otherDirectionsDoNotCount() {
        show()
        touch {
            down(center)
            drag((-200).dp)
            up()
            down(center)
            drag(0.dp, right = 150.dp)
            up()
        }
        assertThat(reveals).isEqualTo(0)
    }

    @Test
    fun aLongCardScrollsFirstAndOnlyANewSwipeAtItsEndReveals() {
        show(height = 800.dp)
        // Far beyond the end in one go: still only scrolling.
        swipeUp(500.dp)
        assertThat(cardTop()).isLessThan(0f)
        assertThat(reveals).isEqualTo(0)
        swipeUp(160.dp)
        assertThat(reveals).isEqualTo(1)
    }

    @Test
    fun disabledItStays() {
        show(enabled = false)
        swipeUp(300.dp)
        assertThat(reveals).isEqualTo(0)
        compose.onNodeWithText("Antwort zeigen").assertDoesNotExist()
    }

    private fun swipeDown(distance: Dp) =
        touch {
            down(Offset(centerX, top + 20.dp.toPx()))
            drag(-distance)
            up()
        }

    @Test
    fun swipingDownTurnsBackOnceTheFingerIsLiftedWithAHint() {
        show(enabled = false, canHide = true)
        touch {
            down(center)
            drag((-160).dp)
        }
        compose.onNodeWithText("Frage zeigen", useUnmergedTree = true).assertExists()
        assertThat(cardTop()).isGreaterThan(0f)
        touch { up() }
        assertThat(hides).isEqualTo(1)
        assertThat(cardTop()).isEqualTo(0f)
        swipeDown(70.dp)
        assertThat(hides).isEqualTo(1)
    }

    @Test
    fun aLongCardScrollsBackFirstAndOnlyANewSwipeAtItsTopTurnsBack() {
        show(enabled = false, height = 800.dp, canHide = true)
        swipeUp(300.dp)
        swipeDown(500.dp)
        assertThat(cardTop()).isEqualTo(0f)
        assertThat(hides).isEqualTo(0)
        swipeDown(160.dp)
        assertThat(hides).isEqualTo(1)
    }

    @Test
    fun withoutHidingSwipingDownDoesNothing() {
        show(enabled = false)
        swipeDown(300.dp)
        assertThat(hides).isEqualTo(0)
        compose.onNodeWithText("Frage zeigen", useUnmergedTree = true).assertDoesNotExist()
    }
}
