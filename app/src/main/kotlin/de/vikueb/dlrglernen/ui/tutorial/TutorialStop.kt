package de.vikueb.dlrglernen.ui.tutorial

import de.vikueb.dlrglernen.ui.navigation.TopLevelDestination

/** What the tutorial can highlight; a screen marks its parts with [tutorialTarget]. */
enum class TutorialTarget {
    ADD_DECK,
    IMPORT_FILE,
    GENERATE_FILE,
    STUDY_BUTTON,
    STUDY_CARD,
    STUDY_ANSWERS,
    DECK_OPTIONS,
    STATS_TAB,
    SETTINGS_TAB,
    AI_PROVIDERS,
    API_KEY,
    ON_DEVICE_MODEL,
    UPDATE_CHECK,
    UPDATE_GUIDE,
    TUTORIAL,
}

/**
 * The stops of the tutorial in order, grouped into six steps (docs/design/f31-tutorial.md). A stop highlights its
 * [targets] on [tab]; at some, tapping the target is what leads on.
 */
enum class TutorialStop(
    val step: Int,
    val tab: TopLevelDestination,
    vararg targets: TutorialTarget,
) {
    WELCOME(1, TopLevelDestination.DECKS),
    AI(2, TopLevelDestination.SETTINGS, TutorialTarget.SETTINGS_TAB),
    AI_SETUP(2, TopLevelDestination.SETTINGS, TutorialTarget.API_KEY, TutorialTarget.ON_DEVICE_MODEL),
    ADD_DECK(3, TopLevelDestination.DECKS, TutorialTarget.ADD_DECK),
    LEARN(4, TopLevelDestination.DECKS, TutorialTarget.STUDY_BUTTON),

    /** On the study screen (or the trial card), not on the tab itself. */
    STUDY(4, TopLevelDestination.DECKS, TutorialTarget.STUDY_CARD, TutorialTarget.STUDY_ANSWERS),
    OPTIONS(5, TopLevelDestination.DECKS, TutorialTarget.DECK_OPTIONS),
    STATS(5, TopLevelDestination.STATS, TutorialTarget.STATS_TAB),
    UPDATES(6, TopLevelDestination.SETTINGS, TutorialTarget.UPDATE_CHECK),
    GUIDE(6, TopLevelDestination.SETTINGS, TutorialTarget.UPDATE_GUIDE),
    FINISH(6, TopLevelDestination.SETTINGS, TutorialTarget.TUTORIAL),
    ;

    val targets: Set<TutorialTarget> = targets.toSet()

    /** [STUDY] is reached only by opening a card, never by the tutorial's own buttons. */
    val next: TutorialStop? get() = if (this == LEARN) OPTIONS else entries.getOrNull(ordinal + 1)

    val previous: TutorialStop? get() = if (this == OPTIONS) LEARN else entries.getOrNull(ordinal - 1)

    /** The learner opens [tab] themselves, coming from the previous one. */
    val opensTab: Boolean get() = this == STATS || this == AI

    /** Opening the target's own screen and coming back leads on. */
    val leadsOnAfterVisit: Boolean get() = this == AI_SETUP || this == GUIDE

    /** What can be used at this stop; [arrived]: its [tab] is open. */
    fun focus(arrived: Boolean): SpotlightFocus =
        when {
            this == STATS && arrived -> SpotlightFocus(emptySet(), usable = false, dimmed = false)

            this == AI && arrived -> SpotlightFocus(setOf(TutorialTarget.AI_PROVIDERS))

            // Tapping it would start the tutorial again.
            this == FINISH -> SpotlightFocus(targets, usable = false)

            else -> SpotlightFocus(targets)
        }

    companion object {
        const val STEPS = 6
    }
}
