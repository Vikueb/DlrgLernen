package de.vikueb.dlrglernen.ui

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retryWhen
import timber.log.Timber

/**
 * Keeps a screen's state flow alive after a failure: logs it with [message], emits [failed], waits for the next
 * [refreshes] signal (a retry button or the screen resuming), emits [retrying] so a repeated failure is visible as
 * a new attempt, and collects the flow again.
 */
fun <T> Flow<T>.retryOnRefresh(
    refreshes: Flow<Unit>,
    failed: T,
    retrying: T,
    message: String,
): Flow<T> =
    retryWhen { cause, _ ->
        Timber.e(cause, message)
        emit(failed)
        refreshes.first()
        emit(retrying)
        true
    }
