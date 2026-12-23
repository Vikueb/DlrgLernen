package de.vikueb.dlrglernen.ui.settings

import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.ai.AiError
import de.vikueb.dlrglernen.domain.ai.AiProvider
import de.vikueb.dlrglernen.security.ApiKey
import de.vikueb.dlrglernen.testing.FakeAiSettings
import de.vikueb.dlrglernen.testing.FakeClipboardScrubber
import de.vikueb.dlrglernen.testing.FakeGeminiConsent
import de.vikueb.dlrglernen.testing.FakeKeyVerifier
import de.vikueb.dlrglernen.testing.FakeSecretStore
import de.vikueb.dlrglernen.testing.MainDispatcherRule
import de.vikueb.dlrglernen.testing.TEST_GEMINI_KEY
import de.vikueb.dlrglernen.testing.TEST_KEY
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class ApiKeyViewModelTest {
    @get:Rule
    val main = MainDispatcherRule()

    private val secrets = FakeSecretStore()
    private val verifier = FakeKeyVerifier()
    private val otherKey = checkNotNull(ApiKey.parse("sk-ant-api03-othersecretZZ99", AiProvider.ANTHROPIC))

    private val clipboard = FakeClipboardScrubber()

    private val settings = FakeAiSettings()

    private val consent = FakeGeminiConsent()

    private fun viewModel() = ApiKeyViewModel(secrets, settings, verifier, clipboard, consent)

    @Test
    fun withoutAKeyTheEntryIsShown() =
        runTest {
            viewModel().state.test {
                assertThat(expectMostRecentItem()).isEqualTo(ApiKeyUiState(loading = false))
            }
        }

    @Test
    fun aValidKeyIsVerifiedThenSaved() =
        runTest {
            val gate = CompletableDeferred<Unit>().also { verifier.gate = it }
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.verifyAndSave(TEST_KEY)
                assertThat(expectMostRecentItem().entry).isEqualTo(KeyEntry.Verifying)
                assertThat(secrets.key.value).isNull()

                gate.complete(Unit)
                assertThat(expectMostRecentItem())
                    .isEqualTo(ApiKeyUiState(keySuffix = "AB12", check = StoredKeyCheck.VALID, loading = false))
            }
            assertThat(verifier.verified).containsExactly(TEST_KEY)
            assertThat(secrets.key.value).isEqualTo(TEST_KEY)
        }

    @Test
    fun theCopiedKeyIsClearedFromTheClipboardOnceSaved() =
        runTest {
            listOf<ApiKeyViewModel.() -> Unit>({ verifyAndSave(TEST_KEY) }, { saveUnchecked(TEST_KEY) }).forEach { save ->
                clipboard.clip = TEST_KEY.value
                val viewModel = viewModel()
                viewModel.state.test {
                    viewModel.save()
                    assertThat(expectMostRecentItem().message).isEqualTo(ApiKeyMessage.CLIPBOARD_CLEARED)
                }
                assertThat(clipboard.clip).isNull()
            }
        }

    @Test
    fun otherClipboardContentIsNoReasonForAMessage() =
        runTest {
            clipboard.clip = "Einkaufsliste"
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.verifyAndSave(TEST_KEY)
                assertThat(expectMostRecentItem().message).isNull()
            }
            assertThat(clipboard.clip).isEqualTo("Einkaufsliste")
        }

    @Test
    fun aKeyThatWasNotSavedStaysOnTheClipboard() =
        runTest {
            clipboard.clip = TEST_KEY.value
            verifier.result = AiError.Unauthorized
            viewModel().verifyAndSave(TEST_KEY)
            secrets.failing = true
            viewModel().saveUnchecked(TEST_KEY)
            assertThat(clipboard.clip).isEqualTo(TEST_KEY.value)
        }

    @Test
    fun aRejectedKeyIsNotSaved() =
        runTest {
            listOf(AiError.Unauthorized, AiError.Forbidden).forEach { error ->
                verifier.result = error
                val viewModel = viewModel()
                viewModel.state.test {
                    viewModel.verifyAndSave(TEST_KEY)
                    assertThat(expectMostRecentItem().entry).isEqualTo(KeyEntry.Failed(EntryError.REJECTED))
                }
                assertThat(secrets.key.value).isNull()
            }
        }

    @Test
    fun networkAndServerFailuresOfferSavingUnchecked() =
        runTest {
            mapOf(
                AiError.Offline to EntryError.NETWORK,
                AiError.Overloaded to EntryError.SERVER,
                AiError.RateLimited(null) to EntryError.SERVER,
                AiError.Unknown to EntryError.SERVER,
            ).forEach { (error, expected) ->
                verifier.result = error
                val viewModel = viewModel()
                viewModel.state.test {
                    viewModel.verifyAndSave(TEST_KEY)
                    val failed = expectMostRecentItem().entry as KeyEntry.Failed
                    assertThat(failed.reason).isEqualTo(expected)
                    assertThat(failed.reason.canSaveUnchecked).isTrue()
                }
                assertThat(secrets.key.value).isNull()
            }
        }

    @Test
    fun aKeyThatMayNotRunTheCheckIsStoredAsUnchecked() =
        runTest {
            verifier.result = AiError.CheckNotAllowed
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.verifyAndSave(TEST_KEY)
                val saved = expectMostRecentItem()
                assertThat(saved.check).isEqualTo(StoredKeyCheck.UNCHECKED)
                assertThat(saved.entry).isEqualTo(KeyEntry.Idle)
                assertThat(saved.message).isEqualTo(ApiKeyMessage.CHECK_NOT_ALLOWED)
                viewModel.messageShown()

                viewModel.verifyStored()
                val checked = expectMostRecentItem()
                assertThat(checked.check).isEqualTo(StoredKeyCheck.UNCHECKED)
                assertThat(checked.message).isEqualTo(ApiKeyMessage.CHECK_NOT_ALLOWED)
            }
            assertThat(secrets.key.value).isEqualTo(TEST_KEY)
        }

    @Test
    fun savingUncheckedStoresTheKeyAsUnchecked() =
        runTest {
            verifier.result = AiError.Offline
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.verifyAndSave(TEST_KEY)
                viewModel.saveUnchecked(TEST_KEY)
                assertThat(expectMostRecentItem())
                    .isEqualTo(ApiKeyUiState(keySuffix = "AB12", check = StoredKeyCheck.UNCHECKED, loading = false))
            }
            assertThat(secrets.key.value).isEqualTo(TEST_KEY)
        }

    @Test
    fun editingClearsTheEntryError() =
        runTest {
            verifier.result = AiError.Unauthorized
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.verifyAndSave(TEST_KEY)
                viewModel.entryEdited()
                assertThat(expectMostRecentItem().entry).isEqualTo(KeyEntry.Idle)
            }
        }

    @Test
    fun replacingKeepsTheOldKeyUntilTheNewOneIsSaved() =
        runTest {
            secrets.key.value = TEST_KEY
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat(expectMostRecentItem().keySuffix).isEqualTo("AB12")
                viewModel.startReplacing()
                assertThat(expectMostRecentItem().replacing).isTrue()
                viewModel.cancelReplacing()
                assertThat(expectMostRecentItem().replacing).isFalse()

                viewModel.startReplacing()
                viewModel.verifyAndSave(otherKey)
                val state = expectMostRecentItem()
                assertThat(state.keySuffix).isEqualTo("ZZ99")
                assertThat(state.replacing).isFalse()
            }
            assertThat(secrets.key.value).isEqualTo(otherKey)
        }

    @Test
    fun checkingTheStoredKey() =
        runTest {
            secrets.key.value = TEST_KEY
            val gate = CompletableDeferred<Unit>().also { verifier.gate = it }
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.verifyStored()
                assertThat(expectMostRecentItem().check).isEqualTo(StoredKeyCheck.VERIFYING)
                gate.complete(Unit)
                assertThat(expectMostRecentItem().check).isEqualTo(StoredKeyCheck.VALID)

                verifier.result = AiError.Unauthorized
                viewModel.verifyStored()
                assertThat(expectMostRecentItem().check).isEqualTo(StoredKeyCheck.INVALID)

                verifier.result = AiError.Offline
                viewModel.verifyStored()
                val offline = expectMostRecentItem()
                assertThat(offline.check).isEqualTo(StoredKeyCheck.UNCHECKED)
                assertThat(offline.message).isEqualTo(ApiKeyMessage.CHECK_FAILED_NETWORK)
                viewModel.messageShown()
                assertThat(expectMostRecentItem().message).isNull()
            }
        }

    @Test
    fun deletingRemovesTheKeyAndSaysSo() =
        runTest {
            secrets.key.value = TEST_KEY
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.delete()
                val state = expectMostRecentItem()
                assertThat(state.keySuffix).isNull()
                assertThat(state.message).isEqualTo(ApiKeyMessage.DELETED)
            }
            assertThat(secrets.key.value).isNull()
        }

    @Test
    fun aFailingStoreIsReportedAtTheEntry() =
        runTest {
            val viewModel = viewModel()
            viewModel.state.test {
                secrets.failing = true
                viewModel.saveUnchecked(TEST_KEY)
                assertThat(expectMostRecentItem().entry).isEqualTo(KeyEntry.Failed(EntryError.SAVE_FAILED))
            }
        }

    @Test
    fun stateNeverContainsTheKey() =
        runTest {
            secrets.key.value = TEST_KEY
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.verifyAndSave(TEST_KEY)
                assertThat(expectMostRecentItem().toString()).doesNotContain("testsecret")
            }
        }

    @Test
    fun managesTheActiveProvidersKeyOnly() =
        runTest {
            settings.provider.value = AiProvider.GEMINI
            secrets.key.value = TEST_KEY
            consent.confirmed.value = true
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat(expectMostRecentItem()).isEqualTo(ApiKeyUiState(provider = AiProvider.GEMINI, loading = false))

                viewModel.verifyAndSave(TEST_GEMINI_KEY)
                assertThat(expectMostRecentItem().keySuffix).isEqualTo("GE34")

                viewModel.delete()
                assertThat(expectMostRecentItem().keySuffix).isNull()
            }
            assertThat(secrets.key(AiProvider.GEMINI).value).isNull()
            assertThat(secrets.key.value).isEqualTo(TEST_KEY)
            assertThat(verifier.providers).containsExactly(AiProvider.GEMINI)
        }

    @Test
    fun aGeminiKeyIsSavedOnlyOnceTheTermsAreConfirmed() =
        runTest {
            settings.provider.value = AiProvider.GEMINI
            val viewModel = viewModel()
            viewModel.state.test {
                val initial = expectMostRecentItem()
                assertThat(initial.termsRequired).isTrue()
                assertThat(initial.termsAccepted).isFalse()
                assertThat(initial.canSave).isFalse()

                viewModel.verifyAndSave(TEST_GEMINI_KEY)
                viewModel.saveUnchecked(TEST_GEMINI_KEY)
                assertThat(secrets.key(AiProvider.GEMINI).value).isNull()
                assertThat(verifier.verified).isEmpty()

                viewModel.acceptTerms(true)
                assertThat(expectMostRecentItem().canSave).isTrue()
                assertThat(consent.confirmations).isEqualTo(0) // ticking alone stores nothing

                viewModel.verifyAndSave(TEST_GEMINI_KEY)
                assertThat(expectMostRecentItem().termsRequired).isFalse()
            }
            assertThat(secrets.key(AiProvider.GEMINI).value).isEqualTo(TEST_GEMINI_KEY)
            assertThat(consent.confirmations).isEqualTo(1)
        }

    @Test
    fun savingWithoutCheckAlsoRecordsTheConfirmation() =
        runTest {
            settings.provider.value = AiProvider.GEMINI
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.acceptTerms(true)
                viewModel.saveUnchecked(TEST_GEMINI_KEY)
                assertThat(expectMostRecentItem().keySuffix).isEqualTo("GE34")
            }
            assertThat(consent.confirmed.value).isTrue()
        }

    @Test
    fun aKeyThatCannotBeStoredRecordsNoConfirmation() =
        runTest {
            settings.provider.value = AiProvider.GEMINI
            secrets.failing = true
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.acceptTerms(true)
                viewModel.saveUnchecked(TEST_GEMINI_KEY)
                assertThat(expectMostRecentItem().entry).isEqualTo(KeyEntry.Failed(EntryError.SAVE_FAILED))
            }
            assertThat(consent.confirmed.value).isFalse()
        }

    @Test
    fun confirmedTermsAreNotAskedAgain() =
        runTest {
            settings.provider.value = AiProvider.GEMINI
            consent.confirmed.value = true
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat(expectMostRecentItem().canSave).isTrue()
                viewModel.verifyAndSave(TEST_GEMINI_KEY)
                assertThat(expectMostRecentItem().keySuffix).isEqualTo("GE34")
            }
            assertThat(consent.confirmations).isEqualTo(0)
        }

    @Test
    fun deletingTheGeminiKeyForgetsTheConfirmation() =
        runTest {
            settings.provider.value = AiProvider.GEMINI
            secrets.key(AiProvider.GEMINI).value = TEST_GEMINI_KEY
            consent.confirmed.value = true
            val viewModel = viewModel()
            viewModel.state.test {
                viewModel.delete()
                val deleted = expectMostRecentItem()
                assertThat(deleted.keySuffix).isNull()
                assertThat(deleted.termsRequired).isTrue()
                assertThat(deleted.termsAccepted).isFalse()
            }
            assertThat(consent.confirmed.value).isFalse()
        }

    @Test
    fun otherProvidersNeedNoConfirmationAndKeepAGivenOne() =
        runTest {
            consent.confirmed.value = true
            secrets.key.value = TEST_KEY
            val viewModel = viewModel()
            viewModel.state.test {
                assertThat(expectMostRecentItem().termsRequired).isFalse()
                viewModel.delete()
                assertThat(expectMostRecentItem().keySuffix).isNull()
            }
            assertThat(consent.confirmed.value).isTrue()
        }
}
