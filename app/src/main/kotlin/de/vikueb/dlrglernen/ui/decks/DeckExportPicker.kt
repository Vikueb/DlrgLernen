package de.vikueb.dlrglernen.ui.decks

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import de.vikueb.dlrglernen.domain.model.DeckId
import timber.log.Timber

/**
 * Lets the user create the export file with the system document creator (SAF, no storage permission, no share
 * sheet or temporary copy) and passes the deck and the created URI to [onCreated]; cancelling does nothing. The file
 * name suggested is `{deck-id}.json` (deck ids are safe as file names).
 */
@Composable
fun rememberDeckExportPicker(onCreated: (DeckId, String) -> Unit): (DeckId) -> Unit {
    // The picked deck survives the activity being recreated while the picker is open.
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DECK_FILE_TYPE)) { uri ->
            val deck = pending
            pending = null
            if (uri != null && deck != null) onCreated(DeckId(deck), uri.toString())
        }
    return { id ->
        pending = id.value
        try {
            launcher.launch("${id.value}.json")
        } catch (e: ActivityNotFoundException) {
            pending = null
            Timber.w(e, "No document creator available")
        }
    }
}

private const val DECK_FILE_TYPE = "application/json"
