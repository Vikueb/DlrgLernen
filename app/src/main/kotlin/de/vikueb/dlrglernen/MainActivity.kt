package de.vikueb.dlrglernen

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import de.vikueb.dlrglernen.ui.DlrgLernenRoot
import de.vikueb.dlrglernen.ui.theme.DlrgTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { DlrgTheme { DlrgLernenRoot() } }
    }
}
