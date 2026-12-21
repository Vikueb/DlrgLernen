package de.vikueb.dlrglernen.ui.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Clock

/** One active card of a deck with its learning state, read-only. */
@HiltViewModel(assistedFactory = CardDetailViewModel.Factory::class)
class CardDetailViewModel
    @AssistedInject
    constructor(
        @Assisted("deckId") deckId: String,
        @Assisted("cardId") cardId: String,
        reviews: ReviewRepository,
        private val chats: ChatRepository,
        clock: Clock,
    ) : ViewModel() {
        /** Takes the route's raw ids; validated here. */
        @AssistedFactory
        interface Factory {
            fun create(
                @Assisted("deckId") deckId: String,
                @Assisted("cardId") cardId: String,
            ): CardDetailViewModel
        }

        private val mutableState = MutableStateFlow<CardDetailUiState>(CardDetailUiState.Loading)
        val state: StateFlow<CardDetailUiState> = mutableState.asStateFlow()

        init {
            val deck = DeckId.parseOrNull(deckId)
            val card = CardId.parseOrNull(cardId)
            viewModelScope.launch {
                mutableState.value =
                    suspendRunCatching { deck?.let { reviews.studyItems(it) }?.find { it.card.id == card } }
                        .fold(
                            onSuccess = { item ->
                                item?.let { CardDetailUiState.Content(it.card, LearningState.of(it.review, clock.zone)) }
                                    ?: CardDetailUiState.NotFound
                            },
                            onFailure = {
                                Timber.e(it, "Cannot load the card")
                                CardDetailUiState.LoadFailed
                            },
                        )
                if (deck != null && card != null && mutableState.value is CardDetailUiState.Content) countChat(deck, card)
            }
        }

        private suspend fun countChat(
            deck: DeckId,
            card: CardId,
        ) = chats
            .observeMessageCount(deck, card)
            .catch { Timber.e(it, "Cannot count the chat") }
            .collect { count ->
                mutableState.update { (it as? CardDetailUiState.Content)?.copy(chatMessages = count) ?: it }
            }
    }
