package de.vikueb.dlrglernen.domain.generation

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.DeckId
import org.junit.Test
import kotlin.random.Random

class NewDeckIdTest {
    @Test
    fun theIdIsAnAsciiSlugOfTheTitleWithARandomSuffix() {
        val id = newDeckId("Sanitätsdienst – Größe & Maße!", emptySet(), Random(1))
        assertThat(id.value).matches("sanitaetsdienst-groesse-masse-[0-9a-f]{6}")
    }

    @Test
    fun theSlugIsShortenedAndNeverEmpty() {
        assertThat(newDeckId("x".repeat(100), emptySet(), Random(1)).value).matches("x{40}-[0-9a-f]{6}")
        assertThat(newDeckId("😀 ★", emptySet(), Random(1)).value).matches("deck-[0-9a-f]{6}")
    }

    @Test
    fun aReservedIdIsRolledAgain() {
        val first = newDeckId("Test", emptySet(), Random(7))
        val second = newDeckId("Test", setOf(DeckId(first.value.uppercase())), Random(7))
        assertThat(second).isNotEqualTo(first)
        assertThat(second.value).startsWith("test-")
    }
}
