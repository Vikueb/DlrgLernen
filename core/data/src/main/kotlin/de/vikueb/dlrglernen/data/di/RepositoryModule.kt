package de.vikueb.dlrglernen.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.data.repository.IndexedDocumentSearch
import de.vikueb.dlrglernen.data.repository.RoomChatRepository
import de.vikueb.dlrglernen.data.repository.RoomDeckRepository
import de.vikueb.dlrglernen.data.repository.RoomReviewRepository
import de.vikueb.dlrglernen.data.repository.RoomSourceDocumentRepository
import de.vikueb.dlrglernen.domain.document.DocumentSearch
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.repository.SourceDocumentRepository

@Module
@InstallIn(SingletonComponent::class)
internal interface RepositoryModule {
    @Binds
    fun deckRepository(repository: RoomDeckRepository): DeckRepository

    @Binds
    fun reviewRepository(repository: RoomReviewRepository): ReviewRepository

    @Binds
    fun chatRepository(repository: RoomChatRepository): ChatRepository

    @Binds
    fun sourceDocumentRepository(repository: RoomSourceDocumentRepository): SourceDocumentRepository

    @Binds
    fun documentSearch(search: IndexedDocumentSearch): DocumentSearch
}
