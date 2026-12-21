package de.vikueb.dlrglernen.domain.util

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlin.coroutines.cancellation.CancellationException

class SuspendRunCatchingTest {
    @Test
    fun wrapsValuesAndFailures() {
        assertThat(suspendRunCatching { 1 }.getOrNull()).isEqualTo(1)
        assertThat(suspendRunCatching { error("boom") }.exceptionOrNull()).hasMessageThat().isEqualTo("boom")
    }

    @Test
    fun rethrowsCancellation() {
        assertThrows(CancellationException::class.java) { suspendRunCatching { throw CancellationException("stop") } }
    }
}
