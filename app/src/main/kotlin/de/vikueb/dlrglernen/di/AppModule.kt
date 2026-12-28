package de.vikueb.dlrglernen.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import de.vikueb.dlrglernen.BuildConfig
import de.vikueb.dlrglernen.domain.format.DeckFormat
import de.vikueb.dlrglernen.domain.fsrs.FsrsScheduler
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.repository.SourceDocumentRepository
import de.vikueb.dlrglernen.domain.session.ObserveDeckOverviews
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.time.ClockTicker
import de.vikueb.dlrglernen.time.Ticker
import de.vikueb.dlrglernen.ui.decks.ContentDeckExporter
import de.vikueb.dlrglernen.ui.decks.DeckExporter
import de.vikueb.dlrglernen.ui.generate.CacheJobDocumentFiles
import de.vikueb.dlrglernen.ui.generate.DeckDescriber
import de.vikueb.dlrglernen.ui.generate.JobDocumentFiles
import de.vikueb.dlrglernen.ui.generate.ResourceDeckDescriber
import de.vikueb.dlrglernen.ui.importing.ContentDocumentReader
import de.vikueb.dlrglernen.ui.importing.ContentSourceReader
import de.vikueb.dlrglernen.ui.importing.DocumentReader
import de.vikueb.dlrglernen.ui.importing.RendererPdfTextReader
import de.vikueb.dlrglernen.ui.importing.SourceAttacher
import de.vikueb.dlrglernen.ui.importing.SourceReader
import de.vikueb.dlrglernen.ui.importing.StoringSourceAttacher
import de.vikueb.dlrglernen.ui.incoming.ContentIncomingFileClassifier
import de.vikueb.dlrglernen.ui.incoming.IncomingFileClassifier
import de.vikueb.dlrglernen.ui.settings.AndroidClipboardScrubber
import de.vikueb.dlrglernen.ui.settings.ClipboardScrubber
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.time.Clock
import java.time.Duration
import kotlin.random.Random

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    /**
     * The device time zone (for "today") with millisecond ticks: the database stores instants as epoch milliseconds,
     * so they round-trip exactly.
     */
    @Provides
    fun clock(): Clock = Clock.tick(Clock.systemDefaultZone(), Duration.ofMillis(1))

    @Provides
    fun ticker(clock: Clock): Ticker = ClockTicker(clock)

    @Provides
    @InstalledVersion
    fun installedVersion(): ReleaseVersion = checkNotNull(ReleaseVersion.parse(BuildConfig.VERSION_NAME.substringBefore('-')))

    @Provides
    @IoDispatcher
    fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @DefaultDispatcher
    fun defaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    fun scheduler() = FsrsScheduler()

    @Provides
    @ExamRandom
    fun examRandom(): Random = Random.Default

    @Provides
    fun deckFormat() = DeckFormat()

    @Provides
    fun deckExporter(exporter: ContentDeckExporter): DeckExporter = exporter

    @Provides
    fun sourceReader(
        @ApplicationContext context: Context,
        @IoDispatcher io: CoroutineDispatcher,
    ): SourceReader = ContentSourceReader(context, io)

    @Provides
    fun incomingFileClassifier(
        @ApplicationContext context: Context,
        @IoDispatcher io: CoroutineDispatcher,
    ): IncomingFileClassifier = ContentIncomingFileClassifier(context, io)

    @Provides
    fun sourceAttacher(
        documents: SourceDocumentRepository,
        @IoDispatcher io: CoroutineDispatcher,
    ): SourceAttacher = StoringSourceAttacher(documents, RendererPdfTextReader, io)

    @Provides
    fun clipboardScrubber(scrubber: AndroidClipboardScrubber): ClipboardScrubber = scrubber

    @Provides
    fun jobDocumentFiles(
        @ApplicationContext context: Context,
    ): JobDocumentFiles = CacheJobDocumentFiles(context.cacheDir)

    @Provides
    fun deckDescriber(describer: ResourceDeckDescriber): DeckDescriber = describer

    @Provides
    fun documentReader(reader: ContentDocumentReader): DocumentReader = reader

    @Provides
    fun observeDeckOverviews(
        decks: DeckRepository,
        reviews: ReviewRepository,
        clock: Clock,
    ) = ObserveDeckOverviews(decks, reviews, clock.zone)
}
