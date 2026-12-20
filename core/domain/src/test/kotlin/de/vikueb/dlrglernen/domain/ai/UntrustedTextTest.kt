package de.vikueb.dlrglernen.domain.ai

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class UntrustedTextTest {
    @Test
    fun removesInvisibleCharactersAndKeepsLineBreaks() {
        val hidden = "a\u202Eb\u200Bc\u0000d\r\n\te\uDB40\uDC41ä🚑"

        assertThat(UntrustedText.sanitize(hidden)).isEqualTo("abcd\n\teä🚑")
    }

    @Test
    fun capsWithoutSplittingACharacter() {
        assertThat(UntrustedText.sanitize("abc", 2)).isEqualTo("ab")
        assertThat(UntrustedText.sanitize("a🚑", 2)).isEqualTo("a")
        assertThat(UntrustedText.sanitize("a🚑", 3)).isEqualTo("a🚑")
    }

    @Test
    fun textOfOnlyInvisibleCharactersIsBlank() {
        assertThat(UntrustedText.isBlank(" \u200B\n\u202E")).isTrue()
        assertThat(UntrustedText.isBlank(" a ")).isFalse()
    }
}
