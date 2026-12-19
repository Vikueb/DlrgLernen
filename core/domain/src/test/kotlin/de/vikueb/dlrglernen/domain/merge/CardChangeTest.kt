package de.vikueb.dlrglernen.domain.merge

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.merge.CardChange.Added
import de.vikueb.dlrglernen.domain.merge.CardChange.Archived
import de.vikueb.dlrglernen.domain.merge.CardChange.Removed
import de.vikueb.dlrglernen.domain.merge.CardChange.Unchanged
import de.vikueb.dlrglernen.domain.merge.CardChange.Updated
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import org.junit.Test

class CardChangeTest {
    private val stored = Card(CardId("1"), QuestionAnswer("Frage?", "alt"), Provenance.AUTHOR)
    private val edited = stored.copy(content = QuestionAnswer("Frage?", "neu"))

    @Test
    fun onlyAddedCardsHaveNoStoredPrevious() {
        assertThat(Added(edited).previous).isNull()
        listOf(Updated(stored, edited), Unchanged(stored), Archived(stored), Removed(stored))
            .forEach { assertThat(it.previous).isSameInstanceAs(stored) }
    }
}
