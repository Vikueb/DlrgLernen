package de.vikueb.dlrglernen.ui.decks

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DeckMessagesTest {
    private val messages = DeckMessages()

    @Test
    fun aMessageStaysUntilItWasShown() {
        val imported = DeckMessage.Imported("San A")
        messages.post(imported)
        assertThat(messages.message.value).isEqualTo(imported)

        messages.shown(imported)
        assertThat(messages.message.value).isNull()
    }

    @Test
    fun showingAnOlderMessageKeepsTheNewerOne() {
        val older = DeckMessage.Imported("San A")
        messages.post(older)
        val deleted = DeckMessage.Deleted()
        messages.post(deleted)

        messages.shown(older)

        assertThat(messages.message.value).isSameInstanceAs(deleted)
    }

    @Test
    fun equalMessagesInARowAreSeparateEvents() {
        val first = DeckMessage.Imported("San A")
        messages.post(first)
        messages.post(DeckMessage.Imported("San A"))
        messages.shown(first)
        assertThat(messages.message.value).isNotNull()
    }
}
