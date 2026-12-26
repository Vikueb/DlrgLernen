package de.vikueb.dlrglernen.lab

import android.os.Build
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON as KEEP_SCREEN_ON

/**
 * The prototype screen. Also started by adb for unattended runs:
 * `adb shell am start -n de.vikueb.dlrglernen.llmlab/de.vikueb.dlrglernen.lab.LabActivity --es run gpu`
 * (`nano`, `gpu`, `cpu` or `quality`; options `--es model e4b`, for `quality` also `--es prompt local` and
 * `--ez passagesOnly true`); force-stop the app between runs so that the peak memory belongs to one backend.
 * The GPU stalls while the screen is off, so the lab turns the screen on over the lock screen and keeps it on while
 * it measures (a lab app only; DLRG Lernen itself never does this).
 */
class LabActivity : ComponentActivity() {
    private val lab: LabViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        if (savedInstanceState == null) {
            val model = intent.getStringExtra("model")
            when (intent.getStringExtra("run")) {
                "nano" -> lab.checkNano()
                "gpu" -> lab.measureGemma(gpu = true, model)
                "cpu" -> lab.measureGemma(gpu = false, model)
                "quality" -> lab.measureQuality(model, intent.getStringExtra("prompt") == "local", intent.hasExtra("passagesOnly"))
            }
        }
        setContent {
            val busy = lab.busy
            LaunchedEffect(busy) {
                if (busy) window.addFlags(KEEP_SCREEN_ON) else window.clearFlags(KEEP_SCREEN_ON)
            }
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
                        Button(onClick = { lab.measureQuality() }, enabled = !lab.busy) {
                            Text(stringResource(R.string.measure_quality))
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
