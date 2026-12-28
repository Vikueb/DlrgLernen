package de.vikueb.dlrglernen.ui.intro

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.ui.theme.prefersReducedMotion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot

/** The intro opens from the splash screen's icon circle (160 dp) to the whole screen. */
private const val REVEAL_MILLIS = 500
private val SPLASH_ICON = 160.dp

/** How long the last frame stays, and how long the intro then takes to fade into the app. */
private const val HOLD_MILLIS = 800
private const val FADE_MILLIS = 400

/** The splash screen waits for the animation at most this long. */
private const val LOAD_TIMEOUT_MILLIS = 2_000L

/** Only a start from the launcher shows the intro; opening or sharing a file, or a recreated activity, does not. */
fun playsIntro(
    action: String?,
    restored: Boolean,
) = action == Intent.ACTION_MAIN && !restored

/**
 * The start animation over the app: the eagle's head grows out of the splash screen's icon circle, the animation plays
 * once, its last frame stays briefly and fades into the app. A tap skips it; with animations turned
 * off, or without the animation (before Android 9), it finishes at once. Decorative, so hidden from accessibility.
 *
 * Drawn outside the app theme, which loads the appearance setting first, on the splash screen's background.
 * [onReady] runs once the first frame can show (or the intro is skipped): the splash screen waits for it. The
 * animation starts once that frame was drawn. [onLastFrame] runs when the last frame stays: the app can compose
 * underneath without the animation stuttering.
 */
@Composable
fun IntroOverlay(
    onReady: () -> Unit,
    onLastFrame: () -> Unit,
    onFinished: () -> Unit,
    reducedMotion: Boolean = LocalContext.current.let { remember(it) { it.prefersReducedMotion() } },
    load: suspend (Context) -> IntroAnimation? = ::loadIntroAnimation,
) {
    val ready by rememberUpdatedState(onReady)
    val lastFrame by rememberUpdatedState(onLastFrame)
    val finish by rememberUpdatedState(onFinished)
    val context = LocalContext.current
    var animation by remember { mutableStateOf<IntroAnimation?>(null) }
    var ended by remember { mutableStateOf(false) }
    val reveal = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    val drawn = remember { CompletableDeferred<Unit>() }
    LaunchedEffect(Unit) {
        val loaded = if (reducedMotion) null else loadOrNull { load(context) }
        if (loaded == null) {
            ready()
            return@LaunchedEffect finish()
        }
        animation = loaded
        ready()
        // Nothing moves before the first frame, matching the splash screen, is on screen: the splash screen may
        // still be waiting for the app underneath.
        drawn.await()
        withFrameNanos {}
        loaded.play { ended = true }
        reveal.animateTo(1f, tween(REVEAL_MILLIS, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(ended) {
        if (!ended) return@LaunchedEffect
        lastFrame()
        alpha.animateTo(0f, tween(FADE_MILLIS, delayMillis = HOLD_MILLIS))
        finish()
    }
    DisposableEffect(animation) {
        val playing = animation
        onDispose { playing?.stop() }
    }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha.value }
            .background(colorResource(R.color.window_background))
            .clearAndSetSemantics {}
            .clickable(interactionSource = null, indication = null) {
                animation?.stop()
                finish()
            },
        contentAlignment = Alignment.Center,
    ) {
        val current = animation ?: return@BoxWithConstraints
        val side = lerp(SPLASH_ICON, minOf(maxWidth, maxHeight), reveal.value)
        val radius = lerp(SPLASH_ICON / 2, hypot(maxWidth.value, maxHeight.value).dp / 2, reveal.value)
        // The yellow of the launcher icon, behind the animation's own.
        val yellow = colorResource(R.color.ic_launcher_background)
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    clip = true
                    shape = GenericShape { size, _ -> addOval(Rect(Offset(size.width / 2, size.height / 2), radius.toPx())) }
                }.drawBehind {
                    drawRect(yellow)
                    drawn.complete(Unit)
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(current.painter, contentDescription = null, modifier = Modifier.size(side))
        }
    }
}

/** The animation, or `null` if it fails or takes too long: the app must start anyway. */
private suspend fun loadOrNull(load: suspend () -> IntroAnimation?): IntroAnimation? =
    try {
        withTimeoutOrNull(LOAD_TIMEOUT_MILLIS) { load() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null // a missing resource or a decoder error only skips the intro
    }

/** The bundled animation, from Android 9 (animated WebP); `null` before. */
private suspend fun loadIntroAnimation(context: Context): IntroAnimation? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) AnimatedImageIntro.load(context) else null

/**
 * Keeps the splash screen (before Android 12: the window background) until [ready]: no frame is drawn before. The
 * splash screen then goes at once instead of fading out, as the first frame shows the same picture.
 */
fun Activity.holdSplashScreenUntil(ready: () -> Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) splashScreen.setOnExitAnimationListener { it.remove() }
    val content = findViewById<View>(android.R.id.content)
    content.viewTreeObserver.addOnPreDrawListener(
        object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean =
                ready().also { if (it) content.viewTreeObserver.removeOnPreDrawListener(this) }
        },
    )
}
