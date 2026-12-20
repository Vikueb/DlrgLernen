package de.vikueb.dlrglernen.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class IdsTest {
    @Test
    fun parseOrNullAcceptsOnlyValidIds() {
        assertThat(DeckId.parseOrNull("san-a")).isEqualTo(DeckId("san-a"))
        assertThat(DeckId.parseOrNull("../etc")).isNull()
        assertThat(DeckId.parseOrNull("")).isNull()
        assertThat(CardId.parseOrNull("san-a.k01.001")).isEqualTo(CardId("san-a.k01.001"))
        assertThat(CardId.parseOrNull("a b")).isNull()
    }
}
