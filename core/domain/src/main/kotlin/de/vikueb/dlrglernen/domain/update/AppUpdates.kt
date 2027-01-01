package de.vikueb.dlrglernen.domain.update

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Whether the app may ask GitHub for new versions: asked once at the first start, changeable in the settings. */
enum class UpdateCheck {
    UNDECIDED,
    ON,
    OFF,
    ;

    companion object {
        /** The choice stored as [stored], or [UNDECIDED] if there is none or it is unknown. */
        fun fromStored(stored: String?): UpdateCheck = entries.firstOrNull { it.name == stored } ?: UNDECIDED
    }
}

/**
 * New versions of the app on GitHub (F.23). Only versions are kept, nothing of a release's text: the notes are
 * untrusted and not needed, and the release page is built by the app ([ReleaseVersion.releasePage]).
 */
interface AppUpdates {
    /** [UpdateCheck.UNDECIDED] until the user answered once, or if it cannot be read. */
    val check: Flow<UpdateCheck>

    suspend fun setCheck(check: UpdateCheck)

    /** The newest release the last check found; null before the first one. */
    val latest: Flow<ReleaseVersion?>

    /** The release the user put off with „Nicht jetzt“: no dialog for it again. */
    val dismissed: Flow<ReleaseVersion?>

    suspend fun dismiss(version: ReleaseVersion)

    /** Asks GitHub if checking is on and the last check is a day old; a failure waits for the next start. */
    suspend fun checkIfDue()
}

/** Stores the user's answer to whether the app may look for new versions; a yes looks at once if due. */
suspend fun AppUpdates.answer(check: Boolean) {
    setCheck(if (check) UpdateCheck.ON else UpdateCheck.OFF)
    if (check) checkIfDue()
}

/** The release the last check found if it is newer than [installed] and checking is on; null otherwise. */
fun AppUpdates.available(installed: ReleaseVersion): Flow<ReleaseVersion?> =
    combine(check, latest) { check, latest -> latest?.takeIf { check == UpdateCheck.ON && it > installed } }
