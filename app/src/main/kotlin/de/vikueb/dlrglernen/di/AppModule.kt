package de.vikueb.dlrglernen.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.Duration

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    /**
     * The device time zone (for "today") with millisecond ticks: the database stores instants as epoch milliseconds,
     * so they round-trip exactly.
     */
    @Provides
    fun clock(): Clock = Clock.tick(Clock.systemDefaultZone(), Duration.ofMillis(1))
}
