package de.vikueb.dlrglernen.testing

import de.vikueb.dlrglernen.domain.fsrs.ReviewResult
import de.vikueb.dlrglernen.domain.merge.MergeResult
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardContent
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.session.DailyCounts
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.security.KeyLoss
import de.vikueb.dlrglernen.security.KeyLossSignal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A clock whose time tests set; Europe/Berlin. */
class MutableClock(
    var now: Instant,
) : Clock() {
    override fun getZone(): ZoneId = ZoneId.of("Europe/Berlin")

    override fun withZone(zone: ZoneId?) = this

    override fun instant() = now
}

fun card(
    id: String,
    content: CardContent = QuestionAnswer("Frage $id", "Antwort $id"),
) = Card(CardId(id), content, Provenance.AUTHOR)

/** Deck summaries only; deck contents are not needed by the UI. */
class FakeDeckRepository(
    vararg summaries: DeckSummary,
) : DeckRepository {
    val summaries = MutableStateFlow(summaries.toList())
    var failing = false

    /** Fails while [failing] when collected, so a retry can succeed. */
    override fun observeSummaries(): Flow<List<DeckSummary>> =
        flow {
            check(!failing) { "database unavailable" }
            emitAll(summaries)
        }

    override suspend fun deck(id: DeckId): Deck? = error("not used")

    override suspend fun create(deck: Deck) = error("not used")

    override suspend fun applyMerge(result: MergeResult) = error("not used")

    override suspend fun update(
        id: DeckId,
        merge: (Deck) -> MergeResult?,
    ): MergeResult? = error("not used")

    override suspend fun delete(id: DeckId) = error("not used")
}

/** Study items of one deck kept in memory; [saveReview] updates them and counts what was studied. */
class FakeReviewRepository(
    items: List<StudyItem> = emptyList(),
) : ReviewRepository {
    val items = MutableStateFlow(items)
    val saved = mutableListOf<ReviewResult>()
    var failSaving = false
    var failLoading = false
    var logs = listOf<ReviewLog>()
    var studied = DailyCounts()
    val studiedSinceCalls = mutableListOf<Instant>()

    /** While set, saving suspends until it completes. */
    var saveGate: CompletableDeferred<Unit>? = null

    override suspend fun studyItems(deckId: DeckId): List<StudyItem> {
        check(!failLoading) { "database unavailable" }
        return items.value
    }

    override fun observeSchedules(): Flow<Map<DeckId, List<ReviewState?>>> =
        items.map { list -> mapOf(DECK_ID to list.map { it.review }) }

    override suspend fun saveReview(
        deckId: DeckId,
        cardId: CardId,
        result: ReviewResult,
    ) {
        saveGate?.await()
        check(!failSaving) { "disk full" }
        saved += result
        items.value = items.value.map { if (it.card.id == cardId) it.copy(review = result.state) else it }
    }

    override suspend fun studiedSince(
        deckId: DeckId,
        since: Instant,
    ): DailyCounts {
        studiedSinceCalls += since
        return studied
    }

    override suspend fun reviewLogs(since: Instant): List<ReviewLog> {
        check(!failLoading) { "database unavailable" }
        return logs.filter { it.reviewedAt >= since }
    }

    override suspend fun reviewDays(zone: ZoneId): Set<LocalDate> {
        check(!failLoading) { "database unavailable" }
        return logs.map { it.reviewedAt.atZone(zone).toLocalDate() }.toSet()
    }

    companion object {
        val DECK_ID = DeckId("san-a")
    }
}

class FakeKeyLossSignal(
    vararg losses: KeyLoss,
) : KeyLossSignal {
    private val state = MutableStateFlow(losses.toSet())
    override val losses: StateFlow<Set<KeyLoss>> = state

    override fun report(loss: KeyLoss) {
        state.value += loss
    }

    override fun acknowledge() {
        state.value = emptySet()
    }
}
