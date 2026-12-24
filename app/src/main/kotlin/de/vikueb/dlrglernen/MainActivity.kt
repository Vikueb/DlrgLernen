package de.vikueb.dlrglernen

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import de.vikueb.dlrglernen.domain.settings.AppearanceSettings
import de.vikueb.dlrglernen.ui.DlrgLernenRoot
import de.vikueb.dlrglernen.ui.incoming.IncomingFileViewModel
import de.vikueb.dlrglernen.ui.incoming.incomingFile
import de.vikueb.dlrglernen.ui.theme.AppTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var appearance: AppearanceSettings

    private val incoming: IncomingFileViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After recreation (rotation, process death) the view model still holds the file; the intent would repeat it.
        if (savedInstanceState == null) incoming.receive(incomingFile(intent))
        setContent {
            AppTheme(appearance) {
                val state by incoming.state.collectAsStateWithLifecycle()
                DlrgLernenRoot(incoming = state, incomingActions = incoming)
            }
        }
    }

    /** A file opened or shared while the app runs (`taskAffinity=""` keeps it in this task's activity). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incoming.receive(incomingFile(intent))
    }
}
