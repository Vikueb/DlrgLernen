package de.vikueb.dlrglernen.domain.merge

import de.vikueb.dlrglernen.domain.model.Deck

enum class ImportStrategy {
    /** Add only cards not yet present; existing cards stay untouched. */
    EXTEND,

    /** The imported deck replaces the existing one; all review progress is discarded. */
    REPLACE,

    /** Update matching cards (keeping progress), add new ones, archive cards missing from the import. */
    UPDATE,
}

/** Counts for a confirmation dialog. */
data class MergeSummary(
    val added: Int = 0,
    val updated: Int = 0,
    val unchanged: Int = 0,
    val archived: Int = 0,
    val removed: Int = 0,
)

data class MergeResult(
    val deck: Deck,
    val changes: List<CardChange>,
) {
    val summary: MergeSummary =
        MergeSummary(
            added = changes.count { it is CardChange.Added },
            updated = changes.count { it is CardChange.Updated },
            unchanged = changes.count { it is CardChange.Unchanged },
            archived = changes.count { it is CardChange.Archived },
            removed = changes.count { it is CardChange.Removed },
        )

    /** True if applying this result deletes existing cards and their review progress. */
    val discardsProgress: Boolean get() = summary.removed > 0
}
