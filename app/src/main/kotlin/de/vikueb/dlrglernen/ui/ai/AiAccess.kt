package de.vikueb.dlrglernen.ui.ai

import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.domain.ai.OnDeviceModelState
import de.vikueb.dlrglernen.domain.ai.OnDeviceModels
import de.vikueb.dlrglernen.security.SecretStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Whether a provider can answer now, and if not, what is missing. */
enum class AiReadiness {
    READY,

    /** A cloud provider without a stored key. */
    NEEDS_KEY,

    /** The on-device model is not installed (yet). */
    NEEDS_MODEL,

    /** The device cannot run the on-device model. */
    UNSUPPORTED,
    ;

    val ready: Boolean get() = this == READY
}

/** The [AiReadiness] of each provider: a stored key for the cloud, an installed model on the device. */
class AiAccess
    @Inject
    constructor(
        private val secretStore: SecretStore,
        private val onDeviceModels: OnDeviceModels,
    ) {
        /** Unreadable state counts as not ready. */
        fun readiness(provider: AiProvider): Flow<AiReadiness> =
            if (provider.usesKey) {
                secretStore
                    .hasApiKey(provider)
                    .map { if (it) AiReadiness.READY else AiReadiness.NEEDS_KEY }
                    .catch { emit(AiReadiness.NEEDS_KEY) }
            } else {
                onDeviceModels.state
                    .map { it.readiness }
                    .catch { emit(AiReadiness.NEEDS_MODEL) }
                    .distinctUntilChanged()
            }

        private val OnDeviceModelState.readiness
            get() =
                when (this) {
                    is OnDeviceModelState.Installed -> AiReadiness.READY
                    OnDeviceModelState.Unsupported -> AiReadiness.UNSUPPORTED
                    else -> AiReadiness.NEEDS_MODEL
                }
    }
