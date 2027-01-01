package de.vikueb.dlrglernen.testing

import de.vikueb.dlrglernen.ai.ApiKeyVerifier
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiEvent
import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSettings
import de.vikueb.dlrglernen.domain.ai.CardTutor
import de.vikueb.dlrglernen.domain.ai.GeminiConsent
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.domain.ai.OnDeviceModels
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.document.DocumentLimits
import de.vikueb.dlrglernen.domain.document.DocumentRejection
import de.vikueb.dlrglernen.domain.document.NewSourceDocument
import de.vikueb.dlrglernen.domain.document.PassageDraft
import de.vikueb.dlrglernen.domain.document.PassageRef
import de.vikueb.dlrglernen.domain.document.SourceDocumentInfo
import de.vikueb.dlrglernen.domain.document.SourceKind
import de.vikueb.dlrglernen.domain.document.SourcePassage
import de.vikueb.dlrglernen.domain.exam.ExamSettings
import de.vikueb.dlrglernen.domain.exam.ExamSettingsRepository
import de.vikueb.dlrglernen.domain.fsrs.ReviewResult
import de.vikueb.dlrglernen.domain.generation.GenerationJob
import de.vikueb.dlrglernen.domain.generation.GenerationJobStore
import de.vikueb.dlrglernen.domain.generation.JobProgress
import de.vikueb.dlrglernen.domain.generation.JobSummary
import de.vikueb.dlrglernen.domain.merge.MergeResult
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardContent
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.ReviewLog
import de.vikueb.dlrglernen.domain.model.ReviewState
import de.vikueb.dlrglernen.domain.model.TextField
import de.vikueb.dlrglernen.domain.repository.ChatRepository
import de.vikueb.dlrglernen.domain.repository.DeckRepository
import de.vikueb.dlrglernen.domain.repository.ReviewRepository
import de.vikueb.dlrglernen.domain.repository.SourceDocumentRepository
import de.vikueb.dlrglernen.domain.session.DailyCounts
import de.vikueb.dlrglernen.domain.session.StudyItem
import de.vikueb.dlrglernen.domain.settings.AnswerInput
import de.vikueb.dlrglernen.domain.settings.AnswerSettings
import de.vikueb.dlrglernen.domain.settings.AppearanceSettings
import de.vikueb.dlrglernen.domain.settings.ThemeMode
import de.vikueb.dlrglernen.domain.tutorial.TutorialProgress
import de.vikueb.dlrglernen.domain.tutorial.TutorialStatus
import de.vikueb.dlrglernen.domain.update.AppUpdates
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.domain.update.UpdateCheck
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.security.KeyLoss
import de.vikueb.dlrglernen.security.KeyLossSignal
import de.vikueb.dlrglernen.security.SecretStore
import de.vikueb.dlrglernen.ui.settings.ClipboardScrubber
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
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

/**
 * Decks in memory. [summaries] can also be set directly (list tests without deck contents); stored decks update it.
 * [failingWrites] makes writes fail; while [writeGate] is set, writes suspend until it completes.
 */
class FakeDeckRepository(
    vararg summaries: DeckSummary,
) : DeckRepository {
    val summaries = MutableStateFlow(summaries.toList())
    val decks = mutableMapOf<DeckId, Deck>()
    var failing = false
    var failingWrites = false
    var writeGate: CompletableDeferred<Unit>? = null
    val merges = mutableListOf<MergeResult>()
    val deleted = mutableListOf<DeckId>()

    /** Writes that got past [writeGate] and [failingWrites]. */
    var writes = 0
        private set

    /** Fails while [failing] when collected, so a retry can succeed. */
    override fun observeSummaries(): Flow<List<DeckSummary>> =
        flow {
            check(!failing) { "database unavailable" }
            emitAll(summaries)
        }

    override suspend fun deck(id: DeckId): Deck? = decks[id]

    override suspend fun create(deck: Deck) {
        write()
        check(deck.id !in decks) { "deck exists" }
        store(deck)
    }

    override suspend fun applyMerge(result: MergeResult) {
        write()
        check(result.deck.id in decks) { "deck missing" }
        merges += result
        store(result.deck)
    }

    override suspend fun update(
        id: DeckId,
        merge: (Deck) -> MergeResult?,
    ): MergeResult? = decks[id]?.let(merge)?.also { applyMerge(it) }

    override suspend fun rename(
        id: DeckId,
        title: String,
    ) {
        require(TextField.TITLE.violation(title) == null) { "invalid title" }
        write()
        store(userDeck(id).copy(title = title))
    }

    override suspend fun changeCategory(
        id: DeckId,
        category: DeckCategory,
    ) {
        write()
        store(userDeck(id).copy(category = category))
    }

    override suspend fun delete(id: DeckId) {
        write()
        check(id in decks || summaries.value.any { it.id == id }) { "no deck" }
        deleted += id
        decks -= id
        summaries.value = summaries.value.filterNot { it.id == id }
    }

    /** Stores [deck] directly, as if it had been there before the test. */
    fun store(deck: Deck) {
        decks[deck.id] = deck
        val summary =
            DeckSummary(
                deck.id,
                deck.title,
                deck.description,
                deck.origin,
                deck.version,
                deck.activeCards.size,
                deck.category,
                deck.passPercent,
            )
        summaries.value = summaries.value.filterNot { it.id == deck.id } + summary
    }

    private suspend fun write() {
        writeGate?.await()
        check(!failingWrites) { "disk full" }
        writes++
    }

    private fun userDeck(id: DeckId) = checkNotNull(decks[id]?.takeIf { it.origin == Deck.Origin.USER }) { "no user deck" }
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

    override suspend fun undoLastReview(
        deckId: DeckId,
        cardId: CardId,
        previous: ReviewState?,
    ) {
        check(!failSaving) { "disk full" }
        saved.removeAt(saved.lastIndex)
        items.value = items.value.map { if (it.card.id == cardId) it.copy(review = previous) else it }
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

/** A test API key; only fakes ever see it. */
val TEST_KEY = checkNotNull(ApiKey.parse("sk-ant-api03-testsecretAB12", AiProvider.ANTHROPIC))

/** A fake Gemini key in the classic format; never a real one. */
val TEST_GEMINI_KEY = checkNotNull(ApiKey.parseInput("AIzaTEST000testsecret" + "0".repeat(14) + "GE34", AiProvider.GEMINI))

/** A fake OpenAI project key; never a real one. */
val TEST_OPENAI_KEY = checkNotNull(ApiKey.parseInput("sk-proj-TEST000" + "0".repeat(40) + "OA56", AiProvider.OPENAI))

/** Chats in memory, keyed by card; [failing] makes reads and writes fail. */
class FakeChatRepository(
    private val now: () -> Instant = { Instant.EPOCH },
) : ChatRepository {
    val chats = MutableStateFlow<Map<Pair<DeckId, CardId>, List<ChatMessage>>>(emptyMap())
    var failing = false
    var failingClear = false
    var clearAllCalls = 0

    /** When set, appending waits for it: a store still in flight. */
    var appendGate: CompletableDeferred<Unit>? = null

    override fun observe(
        deckId: DeckId,
        cardId: CardId,
    ): Flow<List<ChatMessage>> =
        flow {
            check(!failing) { "database unavailable" }
            emitAll(chats.map { it[deckId to cardId].orEmpty() })
        }

    override fun observeMessageCount(
        deckId: DeckId,
        cardId: CardId,
    ): Flow<Int> = observe(deckId, cardId).map { it.size }

    override fun observeCardsWithChat(deckId: DeckId): Flow<Set<CardId>> =
        chats.map { all -> all.filter { it.key.first == deckId && it.value.isNotEmpty() }.keys.mapTo(mutableSetOf()) { it.second } }

    override fun observeChatCount(): Flow<Int> =
        flow {
            check(!failing) { "database unavailable" }
            emitAll(chats.map { all -> all.count { it.value.isNotEmpty() } })
        }

    override suspend fun appendExchange(
        deckId: DeckId,
        cardId: CardId,
        question: String,
        answer: String,
        answerStatus: ChatMessage.Status,
        passages: List<PassageRef>?,
    ) {
        check(!failing) { "disk full" }
        appendGate?.await()
        val exchange =
            listOf(
                ChatMessage(ChatMessage.Role.USER, question, now()),
                ChatMessage(ChatMessage.Role.ASSISTANT, answer, now(), answerStatus, passages),
            )
        chats.value += (deckId to cardId) to chats.value[deckId to cardId].orEmpty() + exchange
    }

    /** When set, removing the last exchange fails. */
    var failingRemove = false

    override suspend fun removeLastExchange(
        deckId: DeckId,
        cardId: CardId,
        question: String,
    ): Boolean {
        check(!failingRemove) { "disk full" }
        val messages = chats.value[deckId to cardId].orEmpty()
        val pair = messages.takeLast(2)
        if (pair.size < 2 || pair[0].role != ChatMessage.Role.USER || pair[0].text != question ||
            pair[1].role != ChatMessage.Role.ASSISTANT
        ) {
            return false
        }
        chats.value += (deckId to cardId) to messages.dropLast(2)
        return true
    }

    override suspend fun clear(
        deckId: DeckId,
        cardId: CardId,
    ) {
        check(!failingClear) { "disk full" }
        chats.value -= deckId to cardId
    }

    override suspend fun clearAll() {
        clearAllCalls++
        check(!failingClear) { "disk full" }
        chats.value = emptyMap()
    }

    fun put(
        deckId: DeckId,
        cardId: CardId,
        vararg messages: ChatMessage,
    ) {
        chats.value += (deckId to cardId) to messages.toList()
    }
}

/** One key per provider; [key] is Anthropic's, [anthropicKey] its initial value. */
class FakeSecretStore(
    anthropicKey: ApiKey? = null,
) : SecretStore {
    private val keys = AiProvider.entries.associateWith { MutableStateFlow<ApiKey?>(null) }
    val key: MutableStateFlow<ApiKey?> = key(AiProvider.ANTHROPIC).also { it.value = anthropicKey }
    var failing = false

    fun key(provider: AiProvider): MutableStateFlow<ApiKey?> = keys.getValue(provider)

    override fun hasApiKey(provider: AiProvider): Flow<Boolean> = key(provider).map { it != null }

    override suspend fun apiKey(provider: AiProvider): ApiKey? {
        check(!failing) { "keystore unavailable" }
        return key(provider).value
    }

    override suspend fun saveApiKey(
        provider: AiProvider,
        key: ApiKey,
    ) {
        check(!failing) { "keystore unavailable" }
        key(provider).value = key
    }

    override suspend fun clearApiKey(provider: AiProvider) {
        key(provider).value = null
    }
}

/** Starts with [choice] for every provider and [provider] active. */
class FakeAiSettings(
    choice: AiModelChoice = AiModelChoice.DEFAULT,
    provider: AiProvider = AiProvider.DEFAULT,
) : AiSettings {
    val models = MutableStateFlow(AiProvider.entries.associateWith { choice })
    override val provider = MutableStateFlow(provider)

    override fun model(provider: AiProvider): Flow<AiModelChoice> = models.map { it.getValue(provider) }

    override suspend fun setProvider(provider: AiProvider) {
        this.provider.value = provider
    }

    override suspend fun setModel(
        provider: AiProvider,
        choice: AiModelChoice,
    ) {
        models.value += provider to choice
    }
}

/** Holds the Gemini terms confirmation in memory; [confirmations] counts [confirm] calls. */
class FakeGeminiConsent(
    confirmed: Boolean = false,
) : GeminiConsent {
    override val confirmed = MutableStateFlow(confirmed)
    override val confirmedAt: Flow<Instant?> = this.confirmed.map { if (it) Instant.EPOCH else null }
    var confirmations = 0
        private set

    override suspend fun confirm() {
        confirmations++
        confirmed.value = true
    }

    override suspend fun clear() {
        confirmed.value = false
    }
}

/** Holds the exam settings per deck in memory. */
class FakeExamSettingsRepository : ExamSettingsRepository {
    val stored = mutableMapOf<DeckId, ExamSettings>()

    override suspend fun get(deckId: DeckId): ExamSettings? = stored[deckId]

    override suspend fun save(
        deckId: DeckId,
        settings: ExamSettings,
    ) {
        stored[deckId] = settings
    }
}

/** Holds the answer input in memory. */
class FakeAnswerSettings(
    input: AnswerInput? = null,
) : AnswerSettings {
    override val answerInput = MutableStateFlow(input)
    var failing = false

    override suspend fun setAnswerInput(input: AnswerInput) {
        check(!failing) { "disk full" }
        answerInput.value = input
    }
}

/** Holds the tutorial's status in memory. */
class FakeTutorialProgress(
    status: TutorialStatus? = null,
) : TutorialProgress {
    override val status = MutableStateFlow(status)
    var failing = false

    override suspend fun setStatus(status: TutorialStatus) {
        check(!failing) { "disk full" }
        this.status.value = status
    }
}

/** Holds the design in memory. */
class FakeAppearanceSettings(
    mode: ThemeMode = ThemeMode.DEFAULT,
) : AppearanceSettings {
    override val themeMode = MutableStateFlow(mode)

    override suspend fun setThemeMode(mode: ThemeMode) {
        themeMode.value = mode
    }
}

/** Holds [clip] like a clipboard; [clearIfHolds] empties it when it equals the secret. */
class FakeClipboardScrubber(
    var clip: String? = null,
) : ClipboardScrubber {
    override fun clearIfHolds(secret: String): Boolean = (clip == secret).also { if (it) clip = null }
}

/** Answers with [result]; while [gate] is set, the check suspends until it completes. */
class FakeKeyVerifier(
    var result: AiError? = null,
) : ApiKeyVerifier {
    val verified = mutableListOf<ApiKey>()
    val providers = mutableListOf<AiProvider>()
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun verify(
        provider: AiProvider,
        key: ApiKey,
    ): AiError? {
        verified += key
        providers += provider
        gate?.await()
        return result
    }
}

/** Each question opens an answer the test sends events into; [cancelled] counts answers stopped by the caller. */
class FakeCardTutor : CardTutor {
    val requests = mutableListOf<TutorRequest>()
    private var channel = Channel<AiEvent>(Channel.UNLIMITED)
    var cancelled = 0

    override fun ask(request: TutorRequest): Flow<AiEvent> {
        requests += request
        val events = Channel<AiEvent>(Channel.UNLIMITED).also { channel = it }
        return events.consumeAsFlow().onCompletion { if (it != null) cancelled++ }
    }

    /** Sends [events] to the open answer; a final event ends it, as the real tutor does. */
    fun send(vararg events: AiEvent) =
        events.forEach {
            channel.trySend(it)
            if (it !is AiEvent.Delta) channel.close()
        }
}

/** Source documents in memory, with the real limits; [failing] makes every call fail. */
class FakeSourceDocumentRepository : SourceDocumentRepository {
    val documents = MutableStateFlow<Map<DeckId, List<Pair<SourceDocumentInfo, List<PassageDraft>>>>>(emptyMap())
    var failing = false
    private var nextId = 1L

    override fun observeDocuments(deckId: DeckId): Flow<List<SourceDocumentInfo>> =
        flow {
            check(!failing) { "database unavailable" }
            emitAll(documents.map { all -> all[deckId].orEmpty().map { it.first } })
        }

    override suspend fun add(
        deckId: DeckId,
        document: NewSourceDocument,
        limits: DocumentLimits,
    ): DocumentRejection? {
        check(!failing) { "disk full" }
        val existing = documents.value[deckId].orEmpty().filterNot { document.sameAs(it.first) }
        limits.rejection(existing.map { it.first }, document)?.let { return it }
        val info = SourceDocumentInfo(nextId++, document.name, document.kind, document.pageCount, document.charCount, Instant.EPOCH)
        documents.value += deckId to existing + (info to document.passages)
        return null
    }

    override suspend fun remove(
        deckId: DeckId,
        documentId: Long,
    ) {
        check(!failing) { "disk full" }
        documents.value += deckId to documents.value[deckId].orEmpty().filterNot { it.first.id == documentId }
    }

    override suspend fun passages(deckId: DeckId): List<SourcePassage> {
        check(!failing) { "database unavailable" }
        var id = 0L
        return documents.value[deckId].orEmpty().flatMap { (info, passages) ->
            passages.map { SourcePassage(++id, info.id, info.name, it.ordinal, it.pageIndex, it.pageLabel, it.text) }
        }
    }

    /** Stores a text document of [passages] for [deckId]. */
    fun put(
        deckId: DeckId,
        name: String,
        vararg passages: String,
    ) {
        val drafts = passages.mapIndexed { index, text -> PassageDraft(index, index, "${index + 1}", text) }
        val info = SourceDocumentInfo(nextId++, name, SourceKind.PDF, passages.size, drafts.sumOf { it.text.length }, Instant.EPOCH)
        documents.value += deckId to documents.value[deckId].orEmpty() + (info to drafts)
    }
}

/** The resumable job in memory; [failing] makes every write fail. */
open class FakeGenerationJobStore : GenerationJobStore {
    val stored = MutableStateFlow<GenerationJob?>(null)
    var document: ByteArray? = null
    var failing = false
    val recorded = mutableListOf<JobProgress>()

    /** While set, storing a job waits for it (e.g. the encryption of a big document). */
    var startGate: CompletableDeferred<Unit>? = null

    override fun observe() =
        stored.map { job ->
            job?.let { JobSummary(it.deckTitle, it.progress.nextChunk, it.chunks, it.progress.cards.size) }
        }

    override suspend fun job() = stored.value

    override suspend fun <T : Any> document(read: (InputStream) -> T): T? =
        document.takeIf { stored.value != null }?.let { read(ByteArrayInputStream(it)) }

    override suspend fun start(
        job: GenerationJob,
        write: (OutputStream) -> Unit,
    ) {
        startGate?.await()
        if (failing) throw IOException("disk full")
        stored.value = job
        this.document = ByteArrayOutputStream().also(write).toByteArray()
    }

    override suspend fun record(progress: JobProgress) {
        if (failing) throw IOException("disk full")
        recorded += progress
        stored.value = stored.value?.copy(progress = progress)
    }

    override suspend fun discard() {
        stored.value = null
        document = null
    }
}

/** Starts without a model on a device that suits [suited]; tests set [current], or replace it with [states]. */
class FakeOnDeviceModels(
    override val suited: OnDeviceModel? = OnDeviceModel.E4B,
    val current: MutableStateFlow<OnDeviceModelState> =
        MutableStateFlow(suited?.let { OnDeviceModelState.Absent(it) } ?: OnDeviceModelState.Unsupported),
    states: Flow<OnDeviceModelState> = current,
) : OnDeviceModels {
    val calls = mutableListOf<String>()

    override val state = states

    override suspend fun installedFile(): File? = null

    override suspend fun download(
        model: OnDeviceModel,
        wifiOnly: Boolean,
    ) {
        calls += "download $model wifiOnly=$wifiOnly"
    }

    override suspend fun cancel() {
        calls += "cancel"
    }

    override suspend fun delete() {
        calls += "delete"
    }
}

/** [found] is what a due check finds; nothing is found before the first one. */
class FakeAppUpdates(
    check: UpdateCheck = UpdateCheck.UNDECIDED,
    private val found: ReleaseVersion? = null,
) : AppUpdates {
    override val check = MutableStateFlow(check)
    override val latest = MutableStateFlow<ReleaseVersion?>(null)
    override val dismissed = MutableStateFlow<ReleaseVersion?>(null)
    var checks = 0

    override suspend fun setCheck(check: UpdateCheck) {
        this.check.value = check
        if (check != UpdateCheck.ON) latest.value = null
    }

    override suspend fun dismiss(version: ReleaseVersion) {
        dismissed.value = version
    }

    override suspend fun checkIfDue() {
        if (check.value != UpdateCheck.ON) return
        checks++
        latest.value = found
    }
}
