package de.vikueb.dlrglernen.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.staticCompositionLocalOf

/** Whether the user turned animations off (animator duration scale 0); provided by [DlrgTheme], set in tests. */
val LocalReducedMotion = staticCompositionLocalOf { false }

internal fun Context.prefersReducedMotion(): Boolean =
    Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
