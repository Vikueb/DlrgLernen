package de.vikueb.dlrglernen.domain.merge

import de.vikueb.dlrglernen.domain.model.Deck

enum class ImportStrategy {
    /** Add only cards not yet present (restoring archived matches); existing cards stay untouched otherwise. */
    EXTEND,

    /** The imported cards replace the existing ones; all review progress is discarded. */
    REPLACE,

    /** Update matching cards (keeping progress), add new ones, archive cards missing from the import. */
    UPDATE,
}

/** Counts for a confirmation dialog; cards that stay archived are not counted. */
data class MergeSummary(
    val added: Int,
    val updated: Int,
    val unchanged: Int,
    val archived: Int,
    val removed: Int,
)

data class MergeResult(
    val deck: Deck,
    val changes: List<CardChange>,
) {
    val summary: MergeSummary =
        MergeSummary(
            added = changes.count { it is CardChange.Added },
            updated = changes.count { it is CardChange.Updated },
            unchanged = changes.count { it is CardChange.Unchanged && !it.previous.archived },
            archived = changes.count { it is CardChange.Archived },
            removed = changes.count { it is CardChange.Removed },
        )

    /** True if applying this result deletes existing cards and their review progress. */
    val discardsProgress: Boolean get() = summary.removed > 0
}
