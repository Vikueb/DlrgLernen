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
    fun rejectsControlAndBidiCharacters() {
        listOf("\u0000", "\r", "\u001b", "\u007f", "\u0085", "‪", "‮", "⁦", "⁩", "\u200E", "\u200F", "\u061C", "\u2028", "\u2029").forEach {
            assertThat(
                TextField.QUESTION.violation("a${it}b"),
            ).isEqualTo(Violation(ValidationCode.INVALID_CHARACTERS, "must not contain control or bidi formatting characters"))
        }
    }
}
