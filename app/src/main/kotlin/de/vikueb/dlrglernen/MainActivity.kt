package de.vikueb.dlrglernen

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import de.vikueb.dlrglernen.domain.settings.AppearanceSettings
import de.vikueb.dlrglernen.ui.DlrgLernenRoot
import de.vikueb.dlrglernen.ui.theme.AppTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    lateinit var appearance: AppearanceSettings

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme(appearance) { DlrgLernenRoot() } }
    }
}
