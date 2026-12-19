package de.vikueb.dlrglernen.domain.merge

import de.vikueb.dlrglernen.domain.model.Card

/** What a merge does to one card. Changes carrying a `previous` card refer to an existing card and its progress. */
sealed interface CardChange {
    /** The card after the merge, or null if it is removed. */
    val result: Card?

    data class Added(
        override val result: Card,
    ) : CardChange

    /** Content changed; the review progress of [previous] is kept. */
    data class Updated(
        val previous: Card,
        override val result: Card,
    ) : CardChange

    data class Unchanged(
        val previous: Card,
    ) : CardChange {
        override val result: Card get() = previous
    }

    /** No longer part of the import; kept (with its progress) but hidden. */
    data class Archived(
        val previous: Card,
    ) : CardChange {
        override val result: Card get() = previous.copy(archived = true)
    }

    /** Deleted together with its review progress (only by [ImportStrategy.REPLACE]). */
    data class Removed(
        val previous: Card,
    ) : CardChange {
        override val result: Card? get() = null
    }
}
