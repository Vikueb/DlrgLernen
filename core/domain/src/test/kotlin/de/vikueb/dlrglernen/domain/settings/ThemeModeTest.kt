package de.vikueb.dlrglernen.domain.settings

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ThemeModeTest {
    @Test
    fun defaultsToTheSystemSetting() {
        assertThat(ThemeMode.DEFAULT).isEqualTo(ThemeMode.SYSTEM)
        assertThat(ThemeMode.fromStored(null)).isEqualTo(ThemeMode.SYSTEM)
        assertThat(ThemeMode.fromStored("PURPLE")).isEqualTo(ThemeMode.SYSTEM)
    }

    @Test
    fun readsAStoredModeByName() {
        assertThat(ThemeMode.fromStored("DARK")).isEqualTo(ThemeMode.DARK)
        assertThat(ThemeMode.fromStored("LIGHT")).isEqualTo(ThemeMode.LIGHT)
    }

    @Test
    fun onlySystemFollowsTheSystem() {
        assertThat(ThemeMode.SYSTEM.isDark(systemDark = true)).isTrue()
        assertThat(ThemeMode.SYSTEM.isDark(systemDark = false)).isFalse()
        assertThat(ThemeMode.LIGHT.isDark(systemDark = true)).isFalse()
        assertThat(ThemeMode.DARK.isDark(systemDark = false)).isTrue()
    }
}
