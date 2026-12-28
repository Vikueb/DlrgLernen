package de.vikueb.dlrglernen.ui.intro

import android.content.Context
import android.content.Intent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IntroOverlayTest {
    @get:Rule
    val compose = createComposeRule()

    private var finished = 0
    private var ready = 0
    private var lastFrames = 0
    private var loads = 0
    private val animation = FakeAnimation()

    private fun show(
        reducedMotion: Boolean = false,
        load: suspend (Context) -> IntroAnimation? = {
            loads++
            animation
        },
    ) = compose.setContent {
        IntroOverlay(
            onReady = { ready++ },
            onLastFrame = { lastFrames++ },
            onFinished = { finished++ },
            reducedMotion = reducedMotion,
            load = load,
        )
    }

    /** The animation starts only once its first frame was drawn; tests draw by capturing the screen. */
    private fun showDrawn() {
        show()
        compose.waitForIdle()
        compose.onRoot().captureToImage()
        compose.waitForIdle()
    }

    @Test
    fun `waits with the animation until its first frame was drawn`() {
        show()
        compose.waitForIdle()

        assertThat(ready).isEqualTo(1)
        assertThat(animation.playing).isFalse()
    }

    @Test
    fun `plays the animation once its first frame was drawn`() {
        showDrawn()

        assertThat(animation.playing).isTrue()
        assertThat(ready).isEqualTo(1)
        assertThat(finished).isEqualTo(0)
    }

    @Test
    fun `finishes once the last frame was held and faded out`() {
        showDrawn()

        animation.end()
        compose.waitForIdle()

        assertThat(lastFrames).isEqualTo(1)
        assertThat(finished).isEqualTo(1)
    }

    @Test
    fun `a tap skips the animation`() {
        show()
        compose.waitForIdle()

        compose.onRoot().performClick()

        assertThat(finished).isEqualTo(1)
        assertThat(animation.playing).isFalse()
    }

    @Test
    fun `finishes without loading when animations are turned off`() {
        show(reducedMotion = true)
        compose.waitForIdle()

        assertThat(finished).isEqualTo(1)
        assertThat(ready).isEqualTo(1)
        assertThat(loads).isEqualTo(0)
    }

    @Test
    fun `finishes when the animation is unavailable`() {
        show(load = { null })
        compose.waitForIdle()

        assertThat(finished).isEqualTo(1)
        assertThat(ready).isEqualTo(1)
    }

    @Test
    fun `finishes when loading fails`() {
        show(load = { error("broken resource") })
        compose.waitForIdle()

        assertThat(finished).isEqualTo(1)
    }

    @Test
    fun `stays hidden from accessibility services`() {
        show()
        compose.waitForIdle()

        compose.onRoot().assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
        assertThat(compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()).isEmpty()
    }

    @Test
    fun `plays only on a fresh start from the launcher`() {
        assertThat(playsIntro(Intent.ACTION_MAIN, restored = false)).isTrue()
        assertThat(playsIntro(Intent.ACTION_MAIN, restored = true)).isFalse()
        assertThat(playsIntro(Intent.ACTION_VIEW, restored = false)).isFalse()
        assertThat(playsIntro(Intent.ACTION_SEND, restored = false)).isFalse()
        assertThat(playsIntro(null, restored = false)).isFalse()
    }

    private class FakeAnimation : IntroAnimation {
        var playing = false
        private var onEnd: (() -> Unit)? = null

        override val painter: Painter =
            object : Painter() {
                override val intrinsicSize = Size(720f, 720f)

                override fun DrawScope.onDraw() = Unit
            }

        override fun play(onEnd: () -> Unit) {
            playing = true
            this.onEnd = onEnd
        }

        override fun stop() {
            playing = false
        }

        fun end() {
            playing = false
            onEnd?.invoke()
        }
    }
}
