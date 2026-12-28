package de.vikueb.dlrglernen.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.di.InstalledVersion
import de.vikueb.dlrglernen.domain.update.AppUpdates
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.domain.update.UpdateCheck
import de.vikueb.dlrglernen.domain.update.available
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What the app asks about updates at the start (F.23). */
sealed interface UpdatePrompt {
    data object None : UpdatePrompt

    /** Once, until answered: may the app ask GitHub for new versions? */
    data object AskToCheck : UpdatePrompt

    /** [version] is newer than the installed app and was not put off. */
    data class Offer(
        val version: ReleaseVersion,
    ) : UpdatePrompt
}

/** What the update dialogs can do. */
interface UpdateActions {
    fun answer(check: Boolean)

    fun postpone()

    fun notNow(version: ReleaseVersion)
}

/** The update question and offer at the start; a due check runs when the app starts (at most once a day). */
@HiltViewModel
class UpdateViewModel
    @Inject
    constructor(
        private val updates: AppUpdates,
        @param:InstalledVersion val installed: ReleaseVersion,
    ) : ViewModel(),
        UpdateActions {
        private val postponed = MutableStateFlow(false)

        /** Null until the stored choice is read. */
        val state: StateFlow<UpdatePrompt?> =
            combine(updates.check, updates.available(installed), updates.dismissed, postponed) { check, available, dismissed, later ->
                when {
                    later -> UpdatePrompt.None
                    check == UpdateCheck.UNDECIDED -> UpdatePrompt.AskToCheck
                    available != null && available != dismissed -> UpdatePrompt.Offer(available)
                    else -> UpdatePrompt.None
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

        init {
            viewModelScope.launch { updates.checkIfDue() }
        }

        override fun answer(check: Boolean) {
            viewModelScope.launch {
                updates.setCheck(if (check) UpdateCheck.ON else UpdateCheck.OFF)
                if (check) updates.checkIfDue()
            }
        }

        /** A dialog was closed without a choice: it comes again at the next start. */
        override fun postpone() {
            postponed.value = true
        }

        /** „Nicht jetzt“ or the release page was opened: no dialog for [version] again (the settings still show it). */
        override fun notNow(version: ReleaseVersion) {
            viewModelScope.launch { updates.dismiss(version) }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
