package de.vikueb.dlrglernen.ui.importing

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import timber.log.Timber

/**
 * Opens the system file picker (SAF, no storage permission) for a deck file and passes the picked URI to [onPicked];
 * cancelling does nothing ([FileTypes.DECK_FILE]).
 */
@Composable
fun rememberDeckFilePicker(onPicked: (String) -> Unit): () -> Unit = rememberDocumentPicker(FileTypes.DECK_FILE, onPicked)

/** Opens the system file picker for a document to create cards from: PDF, plain text or Markdown. */
@Composable
fun rememberSourcePicker(onPicked: (String) -> Unit): () -> Unit = rememberDocumentPicker(FileTypes.DOCUMENT, onPicked)

@Composable
private fun rememberDocumentPicker(
    types: Array<String>,
    onPicked: (String) -> Unit,
): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { onPicked(it.toString()) } }
    return {
        try {
            launcher.launch(types)
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "No document picker available")
        }
    }
}
