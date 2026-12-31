package de.vikueb.dlrglernen.data.repository

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.NOW
import de.vikueb.dlrglernen.data.access
import de.vikueb.dlrglernen.data.deck
import de.vikueb.dlrglernen.data.firstReview
import de.vikueb.dlrglernen.data.inMemoryDatabase
import de.vikueb.dlrglernen.data.qa
import de.vikueb.dlrglernen.data.rowCount
import de.vikueb.dlrglernen.domain.fsrs.FsrsScheduler
import de.vikueb.dlrglernen.domain.merge.ImportStrategy
import de.vikueb.dlrglernen.domain.merge.mergeDeck
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.session.DailyCounts
import de.vikueb.dlrglernen.domain.session.StudyItem
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class RoomReviewRepositoryTest {
    private val db = inMemoryDatabase()
    private val reviews = RoomReviewRepository(db.access())
    private val sanA = DeckId("san-a")

    @After
    fun closeDb() = db.close()

    @Test
    fun listsActiveCardsInDeckOrderWithTheirState() =
        runTest {
            RoomDeckRepository(db.access()).create(deck(qa("2"), qa("archived").copy(archived = true), qa("1")))
            val review = firstReview()

            reviews.saveReview(sanA, CardId("1"), review)

            assertThat(reviews.studyItems(sanA))
                .containsExactly(StudyItem(qa("2"), null), StudyItem(qa("1"), review.state))
                .inOrder()
        }

    @Test
    fun observesTheSchedulesOfActiveCardsPerDeck() =
        runTest {
            val decks = RoomDeckRepository(db.access())
            decks.create(deck(qa("new"), qa("seen"), qa("archived").copy(archived = true)))
            decks.create(deck(id = "empty"))
            val review = firstReview()

            reviews.observeSchedules().test {
                assertThat(awaitItem()).isEqualTo(mapOf(sanA to listOf(null, null)))
                reviews.saveReview(sanA, CardId("seen"), review)
                assertThat(awaitItem()).isEqualTo(mapOf(sanA to listOf(null, review.state)))
            }
        }

    @Test
    fun replacesTheStateAndLogsEveryReview() =
        runTest {
            RoomDeckRepository(db.access()).create(deck(qa("1")))
            val first = firstReview(Rating.AGAIN)
            val second = FsrsScheduler().review(first.state, Rating.GOOD, NOW + Duration.ofMinutes(5))

            reviews.saveReview(sanA, CardId("1"), first)
            reviews.saveReview(sanA, CardId("1"), second)

            assertThat(reviews.studyItems(sanA).single().review).isEqualTo(second.state)
            assertThat(db.rowCount("review_logs")).isEqualTo(2)
        }

    @Test
    fun undoingAReviewRestoresTheStateBeforeAndRemovesOnlyItsLog() =
        runTest {
            RoomDeckRepository(db.access()).create(deck(qa("1"), qa("2")))
            val first = firstReview(Rating.AGAIN)
            val second = FsrsScheduler().review(first.state, Rating.GOOD, NOW + Duration.ofMinutes(5))
            reviews.saveReview(sanA, CardId("1"), first)
            reviews.saveReview(sanA, CardId("2"), firstReview())
            reviews.saveReview(sanA, CardId("1"), second)

            reviews.undoLastReview(sanA, CardId("1"), previous = first.state)

            assertThat(reviews.studyItems(sanA).first().review).isEqualTo(first.state)
            assertThat(reviews.reviewLogs(NOW)).containsExactly(first.log, firstReview().log)
        }

    @Test
    fun undoingTheFirstReviewMakesTheCardNewAgain() =
        runTest {
            RoomDeckRepository(db.access()).create(deck(qa("1")))
            reviews.saveReview(sanA, CardId("1"), firstReview())

            reviews.undoLastReview(sanA, CardId("1"), previous = null)

            assertThat(reviews.studyItems(sanA)).containsExactly(StudyItem(qa("1"), null))
            assertThat(reviews.studiedSince(sanA, NOW)).isEqualTo(DailyCounts())
        }

    @Test
    fun refusesToReviewAnUnknownCardWithoutStoringAnything() =
        runTest {
            RoomDeckRepository(db.access()).create(deck(qa("1")))

            assertThat(runCatching { reviews.saveReview(sanA, CardId("2"), firstReview()) }.isFailure).isTrue()
            assertThat(db.rowCount("review_logs")).isEqualTo(0)
        }

    @Test
    fun countsFirstReviewsAsNewAndReviewPhaseReviewsButNoStepRepeats() =
        runTest {
            val decks = RoomDeckRepository(db.access())
            decks.create(deck(qa("new"), qa("step"), qa("graduated"), qa("old")))
            decks.create(deck(qa("other"), id = "other"))
            val scheduler = FsrsScheduler()
            val graduated = firstReview(Rating.EASY, at = NOW - Duration.ofDays(10))
            val step = firstReview(Rating.AGAIN, at = NOW - Duration.ofDays(1))
            reviews.saveReview(sanA, CardId("graduated"), graduated)
            reviews.saveReview(sanA, CardId("step"), step)
            reviews.saveReview(sanA, CardId("old"), firstReview(at = NOW - Duration.ofDays(1)))

            reviews.saveReview(sanA, CardId("new"), firstReview(at = NOW))
            reviews.saveReview(sanA, CardId("step"), scheduler.review(step.state, Rating.GOOD, NOW))
            reviews.saveReview(sanA, CardId("graduated"), scheduler.review(graduated.state, Rating.GOOD, NOW))
            reviews.saveReview(DeckId("other"), CardId("other"), firstReview(at = NOW))

            assertThat(reviews.studiedSince(sanA, NOW)).isEqualTo(DailyCounts(newCards = 1, reviews = 1))
        }

    @Test
    fun keepsReviewLogsOfRemovedCardsAndDeletedDecks() =
        runTest {
            val decks = RoomDeckRepository(db.access())
            val stored = deck(qa("1"), origin = Deck.Origin.USER)
            decks.create(stored)
            val review = firstReview()
            reviews.saveReview(sanA, CardId("1"), review)

            decks.applyMerge(mergeDeck(stored, ImportedDeck(sanA, "San A", "", 1, listOf(qa("2"))), ImportStrategy.REPLACE))
            decks.delete(sanA)

            assertThat(reviews.reviewLogs(NOW - Duration.ofDays(1))).containsExactly(review.log)
            assertThat(reviews.reviewLogs(NOW + Duration.ofSeconds(1))).isEmpty()
            assertThat(db.rowCount("review_states")).isEqualTo(0)
        }

    @Test
    fun reviewDaysAreTheDistinctLocalDaysOfAllReviews() =
        runTest {
            RoomDeckRepository(db.access()).create(deck(qa("1")))
            val berlin = ZoneId.of("Europe/Berlin")
            val reviewTimes =
                listOf("2026-10-01T23:59:59", "2026-10-02T00:00", "2026-10-02T12:00", "2026-12-20T00:14:59")
                    .map { LocalDateTime.parse(it).atZone(berlin).toInstant() }
            reviewTimes.forEach { reviews.saveReview(sanA, CardId("1"), firstReview(at = it)) }

            assertThat(reviews.reviewDays(berlin))
                .containsExactly(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-02"), LocalDate.parse("2026-12-20"))
            // UTC+5:45: days must not be cut at whole hours.
            val kathmandu = ZoneId.of("Asia/Kathmandu")
            reviews.saveReview(sanA, CardId("1"), firstReview(at = LocalDateTime.parse("2026-11-05T00:05").atZone(kathmandu).toInstant()))
            assertThat(reviews.reviewDays(kathmandu)).contains(LocalDate.parse("2026-11-05"))
            assertThat(reviews.reviewDays(kathmandu)).doesNotContain(LocalDate.parse("2026-11-04"))
        }
}
