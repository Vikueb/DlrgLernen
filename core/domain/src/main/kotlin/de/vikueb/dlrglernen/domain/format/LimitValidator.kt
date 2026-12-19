package de.vikueb.dlrglernen.domain.format

/** Checks a decoded deck file against [DeckFormatLimits]; semantic rules are left to the domain model. */
internal class LimitValidator(
    private val limits: DeckFormatLimits,
) {
    private val errors = mutableListOf<ValidationError>()

    fun validate(file: DeckFileDto): List<ValidationError> {
        with(file.deck) {
            short("$.deck.id", id)
            short("$.deck.title", title)
            long("$.deck.description", description)
        }
        if (count("$.cards", file.cards, limits.maxCards)) {
            file.cards.forEachIndexed { index, card -> validate("$.cards[$index]", card) }
        }
        return errors.toList()
    }

    private fun validate(
        path: String,
        card: CardDto,
    ) {
        card.id?.let { short("$path.id", it) }
        text("$path.question", card.question, limits.maxQuestionLength)
        card.answer?.let { long("$path.answer", it) }
        card.explanation?.let { long("$path.explanation", it) }
        card.source?.let { short("$path.source", it) }
        card.options?.let { options -> each("$path.options", options, limits.maxOptions) { p, option -> short(p, option) } }
        card.correct?.let { count("$path.correct", it, limits.maxOptions) }
        each("$path.tags", card.tags, limits.maxTags) { p, tag -> short(p, tag) }
        each("$path.flags", card.flags, limits.maxFlags) { p, flag ->
            long("$p.note", flag.note)
            flag.reference?.let { short("$p.reference", it) }
        }
    }

    private fun <T> each(
        path: String,
        items: List<T>,
        max: Int,
        check: (String, T) -> Unit,
    ) {
        if (count(path, items, max)) items.forEachIndexed { index, item -> check("$path[$index]", item) }
    }

    private fun count(
        path: String,
        items: List<*>,
        max: Int,
    ) = (items.size <= max).also { if (!it) errors += ValidationError(path, "must contain at most $max entries") }

    private fun short(
        path: String,
        value: String,
    ) = text(path, value, limits.maxShortTextLength)

    private fun long(
        path: String,
        value: String,
    ) = text(path, value, limits.maxTextLength)

    private fun text(
        path: String,
        value: String,
        max: Int,
    ) {
        if (value.length > max) errors += ValidationError(path, "must be at most $max characters")
    }
}
