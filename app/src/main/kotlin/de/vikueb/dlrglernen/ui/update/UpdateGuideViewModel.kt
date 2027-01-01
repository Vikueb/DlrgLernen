package de.vikueb.dlrglernen.ui.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.di.InstalledVersion
import de.vikueb.dlrglernen.domain.update.AppUpdates
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import de.vikueb.dlrglernen.domain.update.available
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** The page the update guide opens: the newer release if the app knows one, else the list of releases. */
@HiltViewModel
class UpdateGuideViewModel
    @Inject
    constructor(
        updates: AppUpdates,
        @InstalledVersion installed: ReleaseVersion,
    ) : ViewModel() {
        val downloadPage: StateFlow<String> =
            updates
                .available(installed)
                .map { it?.releasePage ?: ReleaseVersion.RELEASES_PAGE }
                .stateIn(viewModelScope, SharingStarted.Eagerly, ReleaseVersion.RELEASES_PAGE)
    }
