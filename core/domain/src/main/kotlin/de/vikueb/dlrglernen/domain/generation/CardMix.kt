package de.vikueb.dlrglernen.domain.generation

/**
 * Which card types a generation run asks for, provider-neutral; the wording of the instruction lives with the
 * provider's prompt. It is a request to the model, not a filter: cards of the other type are kept for the review.
 */
enum class CardMix {
    /** About a third multiple choice, the rest question/answer. */
    MIXED,

    /** About four in five multiple choice, as in the DLRG theory exams. */
    MOSTLY_MC,

    ONLY_MC,

    ONLY_QA,
    ;

    companion object {
        /** The behaviour before the choice existed. */
        val DEFAULT = MIXED
    }
}
