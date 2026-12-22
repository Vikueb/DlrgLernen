package de.vikueb.dlrglernen.domain.session

import de.vikueb.dlrglernen.domain.model.MultipleChoice
import java.time.Duration
import java.time.Instant

/** Only the multiple-choice cards, in their order (the filter „Nur Multiple Choice“). */
fun List<StudyItem>.multipleChoiceOnly(): List<StudyItem> = filter { it.card.content is MultipleChoice }

/**
 * What a deck offers to study now, for all active cards ([all]) and for its multiple-choice cards only
 * ([multipleChoice]); [multipleChoiceCards] and [activeCards] count the active cards.
 */
data class StudyOptions(
    val all: StudyCounts,
    val multipleChoice: StudyCounts,
    val multipleChoiceCards: Int,
    val activeCards: Int,
) {
    /** The filter only changes something when the deck mixes multiple-choice and other cards. */
    val offersMultipleChoiceFilter: Boolean get() = multipleChoiceCards in 1 until activeCards
}

/** The counts [planStudySession] would yield for [items], once for all cards and once for multiple choice only. */
fun studyOptions(
    items: List<StudyItem>,
    now: Instant,
    limits: DailyLimits = DailyLimits(),
    studiedToday: DailyCounts = DailyCounts(),
    learnAhead: Duration = DEFAULT_LEARN_AHEAD,
    startOfNextDay: Instant? = null,
): StudyOptions {
    val active = items.filterNot { it.card.archived }
    val multipleChoice = active.multipleChoiceOnly()

    fun count(of: List<StudyItem>) = countStudyCards(of.map { it.review }, now, limits, studiedToday, learnAhead, startOfNextDay)
    return StudyOptions(count(active), count(multipleChoice), multipleChoice.size, active.size)
}
