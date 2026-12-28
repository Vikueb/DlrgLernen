package de.vikueb.dlrglernen.data.di

import android.content.Context
import android.content.pm.ApplicationInfo
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.data.bundled.AssetDeckSource
import de.vikueb.dlrglernen.domain.bundled.AddCatalogDeck
import de.vikueb.dlrglernen.domain.bundled.BundledDeckCatalog
import de.vikueb.dlrglernen.domain.bundled.DeckCatalog
import de.vikueb.dlrglernen.domain.bundled.SyncBundledDecks
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object BundledDeckModule {
    @Provides
    @Singleton
    @ApplicationScope
    fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Invalid bundled decks are errors in debuggable builds and skipped (and reported) in release builds. */
    @Provides
    fun syncBundledDecks(
        @ApplicationContext context: Context,
        decks: DeckRepository,
    ) = SyncBundledDecks(
        source = AssetDeckSource(context.assets, Dispatchers.IO),
        decks = decks,
        failOnInvalidFile = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0,
    )

    /** The decks to add under „Decks entdecken“: today the shipped ones (no network). */
    @Provides
    fun deckCatalog(
        @ApplicationContext context: Context,
    ): DeckCatalog = BundledDeckCatalog(AssetDeckSource(context.assets, Dispatchers.IO))

    @Provides
    fun addCatalogDeck(
        catalog: DeckCatalog,
        decks: DeckRepository,
    ) = AddCatalogDeck(catalog, decks)
}
