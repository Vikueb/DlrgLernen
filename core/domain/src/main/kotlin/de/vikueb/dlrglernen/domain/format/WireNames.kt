package de.vikueb.dlrglernen.domain.format

import kotlinx.serialization.descriptors.SerialDescriptor

/** Field names and enum spellings of the wire format. */
internal object WireNames {
    const val TYPE_QA = "qa"
    const val TYPE_MC = "mc"
    val CARD_TYPES = listOf(TYPE_QA, TYPE_MC)

    val ROOT_FIELDS = DeckFileDto.serializer().descriptor.fieldNames()
    val DECK_FIELDS = DeckMetaDto.serializer().descriptor.fieldNames()
    val FLAG_FIELDS = ContentFlagDto.serializer().descriptor.fieldNames()
    val CARD_FIELDS = CardDto.serializer().descriptor.fieldNames()
    val QA_FIELDS = CARD_FIELDS - setOf("options", "correct", "explanation")
    val MC_FIELDS = CARD_FIELDS - "answer"

    /** Enum constants are written in lowercase. */
    fun <E : Enum<E>> wireName(value: E) = value.name.lowercase()

    private fun SerialDescriptor.fieldNames() = (0 until elementsCount).map(::getElementName).toSet()
}
