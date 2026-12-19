package de.vikueb.dlrglernen.domain.format

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Wire representation of a deck file (see docs/deck-format.md); kept separate from the domain model. */
@Serializable
@SerialName("DeckFile")
internal data class DeckFileDto(
    val formatVersion: Int,
    val deck: DeckMetaDto,
    val cards: List<CardDto>,
)

@Serializable
@SerialName("DeckMeta")
internal data class DeckMetaDto(
    val id: String,
    val title: String,
    val description: String = "",
    val version: Int,
)

@Serializable
@SerialName("Card")
internal data class CardDto(
    val id: String? = null,
    val type: String,
    val question: String,
    val answer: String? = null,
    val options: List<String>? = null,
    val correct: List<Int>? = null,
    val explanation: String? = null,
    val source: String? = null,
    val tags: List<String> = emptyList(),
    val flags: List<ContentFlagDto> = emptyList(),
)

@Serializable
@SerialName("ContentFlag")
internal data class ContentFlagDto(
    val severity: String,
    val note: String,
    val reference: String? = null,
)
