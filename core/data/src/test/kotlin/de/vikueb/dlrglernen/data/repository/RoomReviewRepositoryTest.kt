package de.vikueb.dlrglernen.data.repository

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.NOW
import de.vikueb.dlrglernen.data.deck
import de.vikueb.dlrglernen.data.firstReview
import de.vikueb.dlrglernen.data.inMemoryDatabase
import de.vikueb.dlrglernen.data.qa
import de.vikueb.dlrglernen.data.rowCount
import de.vikueb.dlrglernen.domain.fsrs.FsrsScheduler
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.session.StudyItem
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class RoomReviewRepositoryTest {
    private val db = inMemoryDatabase()
    private val reviews = RoomReviewRepository(db)
    private val sanA = DeckId("san-a")

    @After
    fun closeDb() = db.close()

    @Test
    fun listsActiveCardsInDeckOrderWithTheirState() =
        runTest {
            RoomDeckRepository(db).create(deck(qa("2"), qa("archived").copy(archived = true), qa("1")))
            val review = firstReview()

            reviews.saveReview(sanA, CardId("1"), review)

            assertThat(reviews.studyItems(sanA))
                .containsExactly(StudyItem(qa("2"), null), StudyItem(qa("1"), review.state))
                .inOrder()
        }

    @Test
    fun replacesTheStateAndLogsEveryReview() =
        runTest {
            RoomDeckRepository(db).create(deck(qa("1")))
            val first = firstReview(Rating.AGAIN)
            val second = FsrsScheduler().review(first.state, Rating.GOOD, NOW + Duration.ofMinutes(5))

            reviews.saveReview(sanA, CardId("1"), first)
            reviews.saveReview(sanA, CardId("1"), second)

            assertThat(reviews.studyItems(sanA).single().review).isEqualTo(second.state)
            assertThat(db.rowCount("review_logs")).isEqualTo(2)
        }

    @Test
    fun refusesToReviewAnUnknownCardWithoutStoringAnything() =
        runTest {
            RoomDeckRepository(db).create(deck(qa("1")))

            assertThat(runCatching { reviews.saveReview(sanA, CardId("2"), firstReview()) }.isFailure).isTrue()
            assertThat(db.rowCount("review_logs")).isEqualTo(0)
        }
}
