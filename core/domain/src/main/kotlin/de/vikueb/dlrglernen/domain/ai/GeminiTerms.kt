package de.vikueb.dlrglernen.domain.ai

import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Google's Gemini API Additional Terms of Service the user confirms before a Gemini key is used. */
object GeminiTerms {
    /** The terms' effective date; a new date asks every user to confirm again. */
    const val VERSION = "2026-03-23"

    const val URL = "https://aistudio.google.com/docs/terms"
}

/**
 * The user's one-time confirmation of [GeminiTerms] (at least 18, own key, Google's rules for the EEA, Switzerland
 * and the UK, data use of the unpaid tier). It documents what the user was told; it is no legal assessment.
 */
interface GeminiConsent {
    /** Whether the current [GeminiTerms.VERSION] is confirmed. */
    val confirmed: Flow<Boolean>

    /** When the current terms were confirmed, or null. */
    val confirmedAt: Flow<Instant?>

    /** Records the confirmation of the current terms with the time. */
    suspend fun confirm()

    /** Forgets the confirmation, e.g. when the Gemini key is deleted: a new key asks again. */
    suspend fun clear()
}
