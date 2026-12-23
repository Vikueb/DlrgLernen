package de.vikueb.dlrglernen.data.settings

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.GeminiTerms
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class DataStoreGeminiConsentTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file get() = File(folder.root, "ai_settings.preferences_pb")
    private val now = Instant.parse("2026-12-23T10:15:30Z")

    private fun TestScope.consent(version: String = GeminiTerms.VERSION) =
        DataStoreGeminiConsent(DataStoreAiSettings.preferences(backgroundScope) { file }, Clock.fixed(now, ZoneOffset.UTC), version)

    @Test
    fun isNotConfirmedUntilTheUserConfirms() =
        runTest {
            val consent = consent()
            consent.confirmed.test {
                assertThat(awaitItem()).isFalse()
                consent.confirm()
                assertThat(awaitItem()).isTrue()
            }
        }

    @Test
    fun storesTheTermsVersionAndTheTime() =
        runTest {
            val consent = consent()
            consent.confirm()

            val stored = String(file.readBytes(), Charsets.ISO_8859_1)
            assertThat(stored).contains(GeminiTerms.VERSION)
            assertThat(stored).contains("gemini_terms_confirmed_at")
            assertThat(consent.confirmedAt.first()).isEqualTo(now)
        }

    @Test
    fun newTermsAskAgain() =
        runTest {
            val scope = backgroundScope
            val store = DataStoreAiSettings.preferences(scope) { file }
            DataStoreGeminiConsent(store, Clock.fixed(now, ZoneOffset.UTC), "2026-03-23").confirm()

            assertThat(DataStoreGeminiConsent(store, Clock.fixed(now, ZoneOffset.UTC), "2027-01-01").confirmed.first()).isFalse()
            assertThat(DataStoreGeminiConsent(store, Clock.fixed(now, ZoneOffset.UTC), "2026-03-23").confirmed.first()).isTrue()
        }

    @Test
    fun clearingAsksAgain() =
        runTest {
            val consent = consent()
            consent.confirm()
            consent.clear()

            assertThat(consent.confirmed.first()).isFalse()
            assertThat(consent.confirmedAt.first()).isNull()
        }
}
