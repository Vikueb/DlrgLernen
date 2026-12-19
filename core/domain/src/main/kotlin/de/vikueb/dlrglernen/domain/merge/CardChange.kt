package de.vikueb.dlrglernen.domain.merge

import de.vikueb.dlrglernen.domain.model.Card

/** What a merge does to one card. */
sealed interface CardChange {
    /**
     * The stored card this change refers to, or null for an added card. The repository finds it by `previous.id`
     * (the result may carry a different id when it was matched by question).
     */
    val previous: Card?

    /** The card after the merge, or null if it is removed. */
    val result: Card?

    data class Added(
        override val result: Card,
    ) : CardChange {
        override val previous: Card? get() = null
    }

    /** Content, id or archived flag changed; the review progress of [previous] is kept. */
    data class Updated(
        override val previous: Card,
        override val result: Card,
    ) : CardChange

    data class Unchanged(
        override val previous: Card,
    ) : CardChange {
        override val result: Card get() = previous
    }

    /** No longer part of the import; kept (with its progress) but hidden. */
    data class Archived(
        override val previous: Card,
    ) : CardChange {
        override val result: Card get() = previous.copy(archived = true)
    }

    /** Deleted together with its review progress (only by [ImportStrategy.REPLACE]). */
    data class Removed(
        override val previous: Card,
    ) : CardChange {
        override val result: Card? get() = null
    }
}
