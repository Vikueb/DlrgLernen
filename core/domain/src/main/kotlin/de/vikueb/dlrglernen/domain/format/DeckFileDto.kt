package de.vikueb.dlrglernen.domain.format

import kotlinx.serialization.Serializable

/*
 * Wire representation of a deck file (see docs/deck-format.md), kept separate from the domain model.
 * Used for encoding; the decoder reads the same field names (taken from these descriptors) with validation.
 */

@Serializable
internal data class DeckFileDto(
    val formatVersion: Int,
    val deck: DeckMetaDto,
    val cards: List<CardDto>,
)

@Serializable
internal data class DeckMetaDto(
    val id: String,
    val title: String,
    val description: String = "",
    val version: Int,
    val category: String? = null,
    val passPercent: Int? = null,
)

@Serializable
internal data class CardDto(
    val id: String,
    val type: String,
    val question: String,
    val answer: String? = null,
    val options: List<String>? = null,
    val correct: List<Int>? = null,
    val explanation: String? = null,
    val provenance: String,
    val source: String? = null,
    val tags: List<String> = emptyList(),
    val flags: List<ContentFlagDto> = emptyList(),
)

@Serializable
internal data class ContentFlagDto(
    val severity: String,
    val note: String,
    val provenance: String,
    val reference: String? = null,
    val links: List<String> = emptyList(),
)
