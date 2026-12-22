package de.vikueb.dlrglernen.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R

/** The states a study, practice or exam session shares before its cards are shown. */
enum class SessionStatus { LOADING, NOT_FOUND, LOAD_FAILED }

/** Loading, or why the session cannot start, with the way back. */
@Composable
fun SessionStatusView(
    status: SessionStatus,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val back = StateAction(stringResource(R.string.navigate_back), onBack)
    when (status) {
        SessionStatus.LOADING -> LoadingState(stringResource(R.string.study_loading), modifier)
        SessionStatus.NOT_FOUND -> ErrorState(stringResource(R.string.study_not_found), modifier, action = back)
        SessionStatus.LOAD_FAILED -> ErrorState(stringResource(R.string.study_load_failed), modifier, action = back)
    }
}
