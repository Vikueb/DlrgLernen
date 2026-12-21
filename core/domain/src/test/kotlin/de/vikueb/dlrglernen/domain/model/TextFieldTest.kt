package de.vikueb.dlrglernen.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TextFieldTest {
    @Test
    fun acceptsTextWithLineBreaksAndTabs() {
        assertThat(TextField.ANSWER.violation("Zeile 1\n\tZeile 2 – äöü 🚑")).isNull()
    }

    @Test
    fun rejectsBlankUnlessAllowed() {
        assertThat(TextField.TITLE.violation(" \n")).isEqualTo(Violation(ValidationCode.BLANK, "must not be blank"))
        assertThat(TextField.DESCRIPTION.violation("")).isNull()
    }

    @Test
    fun lengthIsCountedInUtf16Units() {
        val max = TextField.TAG.maxLength
        assertThat(TextField.TAG.violation("🚑".repeat(max / 2))).isNull()
        assertThat(
            TextField.TAG.violation("🚑".repeat(max / 2) + "x"),
        ).isEqualTo(Violation(ValidationCode.TOO_LONG, "must be at most $max characters"))
    }

    @Test
    fun rejectsInvisibleFormatCharactersThatCouldHideOrDisguiseText() {
        // Zero-width space and non-joiner, word joiner, byte order mark, Mongolian vowel separator, a tag character.
        listOf("\u200B", "\u200C", "\u2060", "\uFEFF", "\u180E", "\uDB40\uDC41").forEach {
            assertThat(TextField.ANSWER.violation("a${it}b"))
                .isEqualTo(Violation(ValidationCode.INVALID_CHARACTERS, INVALID_MESSAGE))
        }
    }

    @Test
    fun allowsSoftHyphensAndEmojiJoiners() {
        assertThat(TextField.QUESTION.violation("HWS-Immobili\u00ADsation")).isNull()
        assertThat(TextField.TAG.violation("\uD83D\uDC69\u200D\u2695\uFE0F")).isNull()
    }

    @Test
    fun rejectsControlAndBidiCharacters() {
        listOf("\u0000", "\r", "\u001b", "\u007f", "\u0085", "‪", "‮", "⁦", "⁩", "\u200E", "\u200F", "\u061C", "\u2028", "\u2029").forEach {
            assertThat(
                TextField.QUESTION.violation("a${it}b"),
            ).isEqualTo(Violation(ValidationCode.INVALID_CHARACTERS, INVALID_MESSAGE))
        }
    }

    private companion object {
        const val INVALID_MESSAGE = "must not contain control or invisible formatting characters"
    }
}
