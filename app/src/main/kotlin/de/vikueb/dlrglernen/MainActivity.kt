package de.vikueb.dlrglernen

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import dagger.hilt.android.AndroidEntryPoint
import de.vikueb.dlrglernen.domain.settings.AppearanceSettings
import de.vikueb.dlrglernen.ui.DlrgLernenRoot
import de.vikueb.dlrglernen.ui.ai.GenerationAccessViewModel
import de.vikueb.dlrglernen.ui.incoming.IncomingFileViewModel
import de.vikueb.dlrglernen.ui.incoming.incomingFile
import de.vikueb.dlrglernen.ui.intro.IntroOverlay
import de.vikueb.dlrglernen.ui.intro.holdSplashScreenUntil
import de.vikueb.dlrglernen.ui.intro.playsIntro
import de.vikueb.dlrglernen.ui.openUpdateGuide
import de.vikueb.dlrglernen.ui.theme.AppTheme
import de.vikueb.dlrglernen.ui.tutorial.TutorialState
import de.vikueb.dlrglernen.ui.tutorial.TutorialViewModel
import de.vikueb.dlrglernen.ui.update.UpdateDialogs
import de.vikueb.dlrglernen.ui.update.UpdateViewModel
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var appearance: AppearanceSettings

    private val incoming: IncomingFileViewModel by viewModels()
    private val generation: GenerationAccessViewModel by viewModels()
    private val updates: UpdateViewModel by viewModels()
    private val tutorial: TutorialViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After recreation (rotation, process death) the view model still holds the file; the intent would repeat it.
        if (savedInstanceState == null) incoming.receive(incomingFile(intent))
        tutorial.decide(fromLauncher = intent.action == Intent.ACTION_MAIN)
        val intro = playsIntro(intent.action, restored = savedInstanceState != null)
        var introReady = false
        var appComposed = false
        // Without the intro, the splash screen stays until the app shows; with it, until the intro's first frame.
        holdSplashScreenUntil { if (intro) introReady else appComposed }
        setContent {
            var showIntro by rememberSaveable { mutableStateOf(intro) }
            // With the intro, the app composes only once the animation's last frame stays: no stutter while it plays.
            var showApp by rememberSaveable { mutableStateOf(!intro) }
            Box {
                if (showApp) {
                    AppTheme(appearance) {
                        SideEffect { appComposed = true }
                        val state by incoming.state.collectAsStateWithLifecycle()
                        val generationAccess by generation.state.collectAsStateWithLifecycle()
                        val tutorialState by tutorial.state.collectAsStateWithLifecycle()
                        val navController = rememberNavController()
                        DlrgLernenRoot(
                            navController = navController,
                            incoming = state,
                            incomingActions = incoming,
                            generation = generationAccess,
                            tutorial = tutorialState,
                            tutorialActions = tutorial,
                        )
                        // One dialog at a time: a file opened with the app and the tutorial (it asks this itself) come first.
                        if (state == null && tutorialState == TutorialState.Hidden) {
                            val prompt by updates.state.collectAsStateWithLifecycle()
                            UpdateDialogs(prompt, updates.installed, updates, onOpenGuide = navController::openUpdateGuide)
                        }
                    }
                }
                if (showIntro) {
                    IntroOverlay(
                        onReady = { introReady = true },
                        onLastFrame = { showApp = true },
                        onFinished = {
                            showApp = true
                            showIntro = false
                        },
                    )
                }
            }
        }
    }

    /** A file opened or shared while the app runs (`taskAffinity=""` keeps it in this task's activity). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incoming.receive(incomingFile(intent))
    }
}
