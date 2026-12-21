package de.vikueb.dlrglernen.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Removes a secret the user copied (e.g. the API key from the console) once the app has stored it. */
fun interface ClipboardScrubber {
    /** Clears the clipboard if its text, trimmed, is exactly [secret]; anything else is left alone. */
    fun clearIfHolds(secret: String): Boolean
}

class AndroidClipboardScrubber
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : ClipboardScrubber {
        private val clipboard = context.getSystemService(ClipboardManager::class.java)

        override fun clearIfHolds(secret: String): Boolean {
            val clip = clipboard?.primaryClip?.takeIf { it.itemCount > 0 } ?: return false
            if (clip
                    .getItemAt(0)
                    .text
                    ?.toString()
                    ?.trim() != secret
            ) {
                return false
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboard.clearPrimaryClip()
            } else {
                clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
            return true
        }
    }
