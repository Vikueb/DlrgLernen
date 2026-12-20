package de.vikueb.dlrglernen.ui

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Test

class RetryOnRefreshTest {
    @Test
    fun failureEmitsFailedThenRetriesOnRefreshAfterEmittingRetrying() =
        runTest {
            val refreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
            var attempts = 0
            val source =
                flow {
                    attempts++
                    if (attempts < 3) error("attempt $attempts fails")
                    emit("content")
                }

            source.retryOnRefresh(refreshes, failed = "failed", retrying = "loading", message = "test").test {
                assertThat(awaitItem()).isEqualTo("failed")
                expectNoEvents()
                refreshes.emit(Unit)
                assertThat(awaitItem()).isEqualTo("loading")
                assertThat(awaitItem()).isEqualTo("failed")
                refreshes.emit(Unit)
                assertThat(awaitItem()).isEqualTo("loading")
                assertThat(awaitItem()).isEqualTo("content")
                awaitComplete()
            }
            assertThat(attempts).isEqualTo(3)
        }
}
