package de.vikueb.dlrglernen

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** The version scheme set in build-logic (`AppVersion`): versionCode follows from the semantic versionName. */
class AppVersionTest {
    @Test
    fun versionNameIsSemantic() {
        assertThat(BuildConfig.VERSION_NAME).matches("""\d+\.\d{1,2}\.\d{1,2}""")
    }

    @Test
    fun versionCodeIsDerivedFromTheVersionName() {
        val (major, minor, patch) = BuildConfig.VERSION_NAME.split('.').map(String::toInt)
        assertThat(BuildConfig.VERSION_CODE).isEqualTo(major * 10_000 + minor * 100 + patch)
    }
}
