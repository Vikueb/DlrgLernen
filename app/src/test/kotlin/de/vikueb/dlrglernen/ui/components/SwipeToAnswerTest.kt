package de.vikueb.dlrglernen.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.ui.setThemed
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SwipeToAnswerTest {
    @get:Rule
    val compose = createComposeRule()

    private val answers = mutableListOf<Boolean>()
    private var enabled by mutableStateOf(true)
    private var canBeKnown by mutableStateOf(true)
    private var failures by mutableIntStateOf(0)

    private fun show() =
        compose.setThemed {
            SwipeToAnswer(canBeKnown, enabled, onAnswer = { answers += it }, resetKey = failures, Modifier.fillMaxSize().testTag("area")) {
                Box(Modifier.fillMaxSize().testTag("card"))
            }
        }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag("area").performTouchInput(block)
        compose.waitForIdle()
    }

    /** Drags by [widths] of the area in small steps. */
    private fun TouchInjectionScope.drag(widths: Float) = repeat(20) { moveBy(Offset(width * widths / 20, 0f)) }

    private fun cardLeft() =
        compose
            .onNodeWithTag("card")
            .fetchSemanticsNode()
            .positionInRoot.x

    @Test
    fun rightMeansKnownAndLeftNotKnown() {
        show()
        touch {
            down(center)
            drag(0.45f)
            up()
        }
        assertThat(answers).containsExactly(true)
        failures++
        compose.waitForIdle()
        touch {
            down(center)
            drag(-0.45f)
            up()
        }
        assertThat(answers).containsExactly(true, false).inOrder()
    }

    @Test
    fun nothingCountsBeforeTheFingerIsLifted() {
        show()
        touch {
            down(center)
            drag(0.45f)
        }
        assertThat(answers).isEmpty()
        assertThat(cardLeft()).isGreaterThan(0f)
        touch { up() }
        assertThat(answers).containsExactly(true)
    }

    @Test
    fun movingTheFingerBackKeepsTheCard() {
        show()
        touch {
            down(center)
            drag(0.45f)
            drag(-0.4f)
            up()
        }
        assertThat(answers).isEmpty()
        assertThat(cardLeft()).isEqualTo(0f)
    }

    @Test
    fun aQuickShortFlickDoesNotCount() {
        show()
        touch {
            down(center)
            repeat(3) { moveBy(Offset(width * 0.07f, 0f), delayMillis = 5) }
            up()
        }
        assertThat(answers).isEmpty()
        assertThat(cardLeft()).isEqualTo(0f)
    }

    @Test
    fun aWrongCardCannotBeSwipedRight() {
        canBeKnown = false
        show()
        touch {
            down(center)
            drag(0.45f)
        }
        assertThat(cardLeft()).isEqualTo(0f)
        touch { up() }
        assertThat(answers).isEmpty()
    }

    @Test
    fun disabledItDoesNotMove() {
        enabled = false
        show()
        touch {
            down(center)
            drag(0.45f)
            up()
        }
        assertThat(answers).isEmpty()
        assertThat(cardLeft()).isEqualTo(0f)
    }

    @Test
    fun aFailedSaveBringsTheCardBack() {
        show()
        touch {
            down(center)
            drag(0.45f)
            up()
        }
        assertThat(cardLeft()).isGreaterThan(0f)
        failures++
        compose.waitForIdle()
        assertThat(cardLeft()).isEqualTo(0f)
    }
}
