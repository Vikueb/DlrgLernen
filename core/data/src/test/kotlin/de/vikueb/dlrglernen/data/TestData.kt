package de.vikueb.dlrglernen.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import de.vikueb.dlrglernen.data.db.DatabaseAccess
import de.vikueb.dlrglernen.data.db.DlrgDatabase
import de.vikueb.dlrglernen.domain.fsrs.FsrsScheduler
import de.vikueb.dlrglernen.domain.fsrs.ReviewResult
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.Rating
import kotlinx.coroutines.Dispatchers
import java.time.Instant

/** Plain in-memory Room: SQLCipher's native library is not available under Robolectric. */
internal fun inMemoryDatabase(): DlrgDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), DlrgDatabase::class.java).build()

internal fun DlrgDatabase.access() = DatabaseAccess({ this }, Dispatchers.IO)

internal val NOW: Instant = Instant.parse("2026-12-19T08:00:00Z")

internal fun qa(
    id: String,
    question: String = "Frage $id?",
    answer: String = "Antwort $id",
) = Card(CardId(id), QuestionAnswer(question, answer), Provenance.AUTHOR)

internal fun deck(
    vararg cards: Card,
    id: String = "san-a",
    title: String = "San A",
    origin: Deck.Origin = Deck.Origin.BUNDLED,
    version: Int = 1,
) = Deck(DeckId(id), title, "", version, origin, cards.toList())

/** The result of reviewing a new card at [at]. */
internal fun firstReview(
    rating: Rating = Rating.GOOD,
    at: Instant = NOW,
): ReviewResult = FsrsScheduler().review(null, rating, at)

/** Number of rows in [table], to check that dependent rows are really gone. */
internal fun DlrgDatabase.rowCount(table: String): Int =
    openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use {
        it.moveToFirst()
        it.getInt(0)
    }
