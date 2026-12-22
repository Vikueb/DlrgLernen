package de.vikueb.dlrglernen.data.db

import de.vikueb.dlrglernen.domain.document.PassageRef
import de.vikueb.dlrglernen.domain.model.CardContent
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import de.vikueb.dlrglernen.domain.model.SourceLink
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * JSON shapes of the structured card columns. They belong to the database schema (not to the deck file format):
 * changing them needs a migration, except for adding a field with a default (older rows simply lack it).
 */
@Serializable
internal sealed interface StoredContent {
    @Serializable
    @SerialName("qa")
    data class Qa(
        val question: String,
        val answer: String,
    ) : StoredContent

    @Serializable
    @SerialName("mc")
    data class Mc(
        val question: String,
        val options: List<String>,
        val correct: List<Int>,
        val explanation: String? = null,
    ) : StoredContent
}

@Serializable
internal data class StoredFlag(
    val severity: ContentFlag.Severity,
    val note: String,
    val provenance: Provenance,
    val reference: String? = null,
    // Added without a migration: rows stored before have no "links" and read as empty.
    val links: List<String> = emptyList(),
)

internal fun CardContent.toStored(): StoredContent =
    when (this) {
        is QuestionAnswer -> StoredContent.Qa(question, answer)
        is MultipleChoice -> StoredContent.Mc(question, options, correctIndices.sorted(), explanation)
    }

internal fun StoredContent.toDomain(): CardContent =
    when (this) {
        is StoredContent.Qa -> QuestionAnswer(question, answer)
        is StoredContent.Mc -> MultipleChoice(question, options, correct.toSet(), explanation)
    }

internal fun ContentFlag.toStored() = StoredFlag(severity, note, provenance, reference, links.map(SourceLink::url))

internal fun StoredFlag.toDomain() = ContentFlag(severity, note, provenance, reference, links.map(::SourceLink))

/** A passage an answer used, as stored in `chat_messages.passageRefs`. */
@Serializable
internal data class StoredPassageRef(
    val passageId: Long,
    val label: String,
    val document: String = "",
    val excerpt: String = "",
)

internal fun PassageRef.toStored() = StoredPassageRef(passageId, citation, documentName, excerpt)

internal fun StoredPassageRef.toDomain() = PassageRef(passageId, label, document, excerpt)
