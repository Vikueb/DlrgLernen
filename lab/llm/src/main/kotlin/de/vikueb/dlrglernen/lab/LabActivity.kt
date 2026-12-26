package de.vikueb.dlrglernen.lab

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

/**
 * The prototype screen. Also started by adb for unattended runs:
 * `adb shell am start -n de.vikueb.dlrglernen.llmlab/de.vikueb.dlrglernen.lab.LabActivity --es run gpu`
 * (`nano`, `gpu` or `cpu`); force-stop the app between runs so that the peak memory belongs to one backend.
 */
class LabActivity : ComponentActivity() {
    private val lab: LabViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            when (intent.getStringExtra("run")) {
                "nano" -> lab.checkNano()
                "gpu" -> lab.measureGemma(gpu = true)
                "cpu" -> lab.measureGemma(gpu = false)
            }
        }
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.safeDrawingPadding().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = lab::checkNano, enabled = !lab.busy) { Text(stringResource(R.string.check_nano)) }
                        Button(onClick = { lab.measureGemma(gpu = true) }, enabled = !lab.busy) {
                            Text(stringResource(R.string.measure_gpu))
                        }
                        Button(onClick = { lab.measureGemma(gpu = false) }, enabled = !lab.busy) {
                            Text(stringResource(R.string.measure_cpu))
                        }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(lab.log) { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
        }
    }
}
