package de.vikueb.dlrglernen.domain.settings

import kotlinx.coroutines.flow.Flow

/** Light or dark design: following the system, or fixed. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
    ;

    /** Whether the app is dark in this mode while the system is [systemDark]. */
    fun isDark(systemDark: Boolean): Boolean =
        when (this) {
            SYSTEM -> systemDark
            LIGHT -> false
            DARK -> true
        }

    companion object {
        val DEFAULT = SYSTEM

        /** The mode stored as [stored], or [DEFAULT] if there is none or it is unknown. */
        fun fromStored(stored: String?): ThemeMode = entries.firstOrNull { it.name == stored } ?: DEFAULT
    }
}

/** How the app looks; stored on the device. */
interface AppearanceSettings {
    /** The chosen mode; [ThemeMode.DEFAULT] until the user picks one or if it cannot be read. */
    val themeMode: Flow<ThemeMode>

    suspend fun setThemeMode(mode: ThemeMode)
}
