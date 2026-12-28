package de.vikueb.dlrglernen.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModel
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.domain.ai.OnDeviceModels
import de.vikueb.dlrglernen.domain.util.suspendRunCatching
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * What the screen „Modell auf dem Gerät“ shows: where the model stands ([model]), the models the device can run
 * ([runnable], the suited one first) and whether a download waits for Wi-Fi ([wifiOnly], on by default: gigabytes).
 */
data class OnDeviceModelUiState(
    val model: OnDeviceModelState? = null,
    val runnable: List<OnDeviceModel> = emptyList(),
    val wifiOnly: Boolean = true,
) {
    /** The models offered besides the installed, offered or failed one. */
    val alternatives: List<OnDeviceModel>
        get() {
            val current =
                when (model) {
                    is OnDeviceModelState.Absent -> model.model
                    is OnDeviceModelState.Installed -> model.model
                    is OnDeviceModelState.Failed -> model.model
                    else -> return emptyList()
                }
            return runnable - current
        }
}

interface OnDeviceModelActions {
    fun download(model: OnDeviceModel)

    fun cancel()

    fun delete()

    fun setWifiOnly(wifiOnly: Boolean)
}

@HiltViewModel
class OnDeviceModelViewModel
    @Inject
    constructor(
        private val models: OnDeviceModels,
    ) : ViewModel(),
        OnDeviceModelActions {
        private val wifiOnly = MutableStateFlow(true)
        private val runnable = models.suited?.let { OnDeviceModel.entries.drop(it.ordinal) }.orEmpty()

        val state: StateFlow<OnDeviceModelUiState> =
            combine(models.state.catch { Timber.e(it, "Cannot read the model state") }, wifiOnly) { model, wifi ->
                OnDeviceModelUiState(model, runnable, wifi)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), OnDeviceModelUiState(runnable = runnable))

        override fun download(model: OnDeviceModel) = run("download") { models.download(model, wifiOnly.value) }

        override fun cancel() = run("cancel the download") { models.cancel() }

        override fun delete() = run("delete the model") { models.delete() }

        override fun setWifiOnly(wifiOnly: Boolean) {
            this.wifiOnly.value = wifiOnly
        }

        private fun run(
            what: String,
            block: suspend () -> Unit,
        ) {
            viewModelScope.launch { suspendRunCatching { block() }.onFailure { Timber.e(it, "Cannot $what") } }
        }

        private companion object {
            const val STOP_TIMEOUT_MILLIS = 5_000L
        }
    }
