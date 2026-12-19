package de.vikueb.dlrglernen.data.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.data.repository.RoomChatRepository
import de.vikueb.dlrglernen.data.repository.RoomDeckRepository
import de.vikueb.dlrglernen.data.repository.RoomReviewRepository
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import java.time.Clock
import java.time.Duration

@Module
@InstallIn(SingletonComponent::class)
internal interface RepositoryModule {
    @Binds
    fun deckRepository(repository: RoomDeckRepository): DeckRepository

    @Binds
    fun reviewRepository(repository: RoomReviewRepository): ReviewRepository

    @Binds
    fun chatRepository(repository: RoomChatRepository): ChatRepository

    companion object {
        /** Millisecond ticks: the database stores instants as epoch milliseconds, so they round-trip exactly. */
        @Provides
        fun clock(): Clock = Clock.tick(Clock.systemUTC(), Duration.ofMillis(1))
    }
}
