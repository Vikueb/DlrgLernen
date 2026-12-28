package de.vikueb.dlrglernen.ui.intro

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import de.vikueb.dlrglernen.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** The start animation: what to draw, and playing it once. */
interface IntroAnimation {
    val painter: Painter

    /** Starts playing; [onEnd] runs once the last frame shows. */
    fun play(onEnd: () -> Unit)

    fun stop()
}

/** `res/raw/intro.webp` (built by `scripts/build_intro.py`), drawn by the platform's animated image decoder. */
@RequiresApi(28)
internal class AnimatedImageIntro private constructor(
    private val drawable: AnimatedImageDrawable,
) : Painter(),
    IntroAnimation,
    Drawable.Callback {
    // Read while drawing, so every new frame redraws the painter.
    private var frame by mutableIntStateOf(0)

    init {
        drawable.repeatCount = 0
        drawable.callback = this
    }

    override val painter: Painter get() = this

    override val intrinsicSize get() = Size(drawable.intrinsicWidth.toFloat(), drawable.intrinsicHeight.toFloat())

    override fun DrawScope.onDraw() {
        frame
        drawable.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
        drawIntoCanvas { drawable.draw(it.nativeCanvas) }
    }

    override fun play(onEnd: () -> Unit) {
        drawable.registerAnimationCallback(
            object : Animatable2.AnimationCallback() {
                override fun onAnimationEnd(drawable: Drawable) = onEnd()
            },
        )
        drawable.start()
    }

    override fun stop() {
        drawable.clearAnimationCallbacks()
        drawable.stop()
    }

    override fun invalidateDrawable(who: Drawable) {
        frame++
    }

    // The decoder animates on its own thread and only asks for redraws.
    override fun scheduleDrawable(
        who: Drawable,
        what: Runnable,
        `when`: Long,
    ) = Unit

    override fun unscheduleDrawable(
        who: Drawable,
        what: Runnable,
    ) = Unit

    companion object {
        suspend fun load(context: Context): IntroAnimation =
            withContext(Dispatchers.IO) {
                val source = ImageDecoder.createSource(context.resources, R.raw.intro)
                AnimatedImageIntro(ImageDecoder.decodeDrawable(source) as AnimatedImageDrawable)
            }
    }
}
