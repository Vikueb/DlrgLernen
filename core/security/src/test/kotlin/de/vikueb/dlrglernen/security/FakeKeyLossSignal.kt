package de.vikueb.dlrglernen.security

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class FakeKeyLossSignal : KeyLossSignal {
    private val state = MutableStateFlow(emptySet<KeyLoss>())
    override val losses: StateFlow<Set<KeyLoss>> = state

    override fun report(loss: KeyLoss) {
        state.value += loss
    }

    override fun acknowledge() {
        state.value = emptySet()
    }
}
