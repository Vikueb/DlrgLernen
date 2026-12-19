package de.vikueb.dlrglernen.security

import android.annotation.SuppressLint
import android.content.SharedPreferences

/**
 * Writes synchronously and fails if the change could not be persisted. Lint's UseKtx is suppressed because the KTX
 * `edit(commit = true)` discards the result of commit(), which must be checked here.
 */
@SuppressLint("UseKtx")
internal fun SharedPreferences.commitOrThrow(change: SharedPreferences.Editor.() -> Unit) {
    check(edit().apply(change).commit()) { "cannot write preferences" }
}
