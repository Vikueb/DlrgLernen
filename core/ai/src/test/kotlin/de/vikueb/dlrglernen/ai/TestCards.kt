package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.domain.ai.AiModelChoice
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.AiSelection
import de.vikueb.dlrglernen.domain.ai.TutorRequest
import de.vikueb.dlrglernen.domain.document.SourcePassage
import de.vikueb.dlrglernen.domain.model.Card
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.ChatMessage
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.security.ApiKey

/** Obviously fake; never a real key. */
internal val TEST_KEY = checkNotNull(ApiKey.parse("sk-ant-test-000", AiProvider.ANTHROPIC))

internal fun qaCard(
    question: String = "Wie oft drückst du?",
    answer: String = "30-mal",
) = Card(CardId("c1"), QuestionAnswer(question, answer), Provenance.AUTHOR)

internal fun request(
    card: Card = qaCard(),
    history: List<ChatMessage> = emptyList(),
    question: String = "Warum?",
    model: AiModelChoice = AiModelChoice.THOROUGH,
    passages: List<SourcePassage> = emptyList(),
    wholeDocument: Boolean = false,
) = TutorRequest(card, "San A", history, question, AiSelection(AiProvider.ANTHROPIC, model), passages, wholeDocument)

internal fun sourcePassage(
    text: String,
    pageLabel: String? = "32",
    id: Long = 1,
    documentId: Long = 1,
    documentName: String = "Teilnehmerunterlage San A",
) = SourcePassage(id, documentId, documentName, id.toInt(), 31, pageLabel, text)
