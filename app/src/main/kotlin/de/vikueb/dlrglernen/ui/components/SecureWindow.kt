package de.vikueb.dlrglernen.ui.components

import android.os.Build
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/**
 * Protects a screen showing or taking a secret while this is composed, and undoes it when the screen leaves:
 * - `FLAG_SECURE`: no screenshots, screen recordings or recent-apps preview.
 * - Android 14+: accessibility data sensitive. Only services declaring themselves accessibility tools (TalkBack,
 *   Switch Access) can read the screen; other apps holding the accessibility permission, a common malware route,
 *   cannot.
 * - Android 8–11: touches are dropped while another app's window covers ours (tapjacking). From Android 12 the system
 *   blocks touches through untrusted overlays itself; filtering there too would only lock out users of screen
 *   dimmers. Targeted at this screen, not app-wide, for the same reason.
 * - Autofill ignores the screen, so no password manager offers to fill in or to save the key.
 *
 * Dialogs open their own windows and are not covered.
 */
@Composable
fun SecureWindow() {
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        val restore = window?.let(::protect)
        onDispose { restore?.invoke() }
    }
}

/** Applies the protections to [window] and returns what restores its previous state. */
private fun protect(window: Window): () -> Unit {
    val decor = window.decorView
    val autofill = decor.importantForAutofill
    val filterTouches = decor.filterTouchesWhenObscured
    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    decor.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) decor.filterTouchesWhenObscured = true
    val accessibility = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) markSensitive(decor) else null
    return {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        decor.importantForAutofill = autofill
        decor.filterTouchesWhenObscured = filterTouches
        accessibility?.invoke()
    }
}

/** Back to the default (AUTO) afterwards: the previous explicit value cannot be read, and the app never sets one. */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
private fun markSensitive(view: View): () -> Unit {
    view.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_YES)
    return { view.setAccessibilityDataSensitive(View.ACCESSIBILITY_DATA_SENSITIVE_AUTO) }
}
