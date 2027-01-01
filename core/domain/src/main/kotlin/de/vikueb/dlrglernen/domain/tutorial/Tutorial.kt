package de.vikueb.dlrglernen.domain.tutorial

import kotlinx.coroutines.flow.Flow

/** Whether the tutorial still comes by itself. */
enum class TutorialStatus {
    /** A new installation: it comes at the next start from the launcher. */
    PENDING,

    /** Finished, skipped, or the app was in use before there was a tutorial. */
    DONE,
    ;

    companion object {
        /** The status stored as [stored]; null if there is none or it is unknown. */
        fun fromStored(stored: String?): TutorialStatus? = entries.firstOrNull { it.name == stored }
    }
}

/** Remembers on the device whether the tutorial still has to come. */
interface TutorialProgress {
    /** Null until the first start decided it. */
    val status: Flow<TutorialStatus?>

    suspend fun setStatus(status: TutorialStatus)
}
