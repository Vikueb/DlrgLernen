package de.vikueb.dlrglernen.ui.study

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import timber.log.Timber

/**
 * Tells [onChange] which cards of [deck] have a stored chat (for the chat badge), as long as the view model lives.
 * Nothing happens for a null [deck] (an invalid route id); a failure only loses the badge.
 */
fun ViewModel.observeCardsWithChat(
    chats: ChatRepository,
    deck: DeckId?,
    onChange: (Set<CardId>) -> Unit,
) {
    deck ?: return
    chats
        .observeCardsWithChat(deck)
        .onEach(onChange)
        .catch { Timber.e(it, "Cannot read which cards have a chat") }
        .launchIn(viewModelScope)
}
