package de.vikueb.dlrglernen.lab

import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** File name of the model, pushed by `adb push` into the app's external files folder. */
const val MODEL_FILE = "gemma-4-E2B-it.litertlm"

/** Runs the probes and measurements and writes them to `results.csv` and `answers.md` next to the model. */
class LabViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val folder = checkNotNull(application.getExternalFilesDir(null))
    val log = mutableStateListOf<String>()
    var busy by mutableStateOf(false)
        private set

    fun checkNano() = work { report(probeNano()) }

    fun measureGemma(gpu: Boolean) =
        work {
            val engine = if (gpu) "Gemma GPU" else "Gemma CPU"
            val model = File(folder, MODEL_FILE)
            if (!model.isFile) return@work report("Modell fehlt: ${model.path}")
            withContext(Dispatchers.Default) {
                GemmaRunner(model.path, getApplication<Application>().cacheDir.path).use { runner ->
                    report("$engine: lädt …")
                    val loadSeconds = runner.load(gpu)
                    report("$engine: geladen in ${"%.1f".format(loadSeconds)} s")
                    LAB_QUESTIONS.forEachIndexed { index, question ->
                        val (answer, info) = runner.ask(question)
                        val metrics =
                            RunMetrics(
                                engine = engine,
                                question = index + 1,
                                loadSeconds = loadSeconds,
                                firstTokenSeconds = info.timeToFirstTokenInSecond,
                                prefillTokens = info.lastPrefillTokenCount,
                                prefillPerSecond = info.lastPrefillTokensPerSecond,
                                decodeTokens = info.lastDecodeTokenCount,
                                decodePerSecond = info.lastDecodeTokensPerSecond,
                                peakMemoryMb = peakResidentMb(File("/proc/self/status").readText()),
                                batteryCelsius = batteryCelsius(),
                            )
                        record(metrics, question, answer)
                    }
                }
            }
        }

    private suspend fun record(
        metrics: RunMetrics,
        question: String,
        answer: String,
    ) {
        val results = File(folder, "results.csv")
        if (!results.exists()) results.writeText("$CSV_HEADER\n")
        results.appendText("${metrics.toCsvRow()}\n")
        File(folder, "answers.md").appendText("## ${metrics.engine}, Frage ${metrics.question}\n\n$question\n\n$answer\n\n")
        report("${metrics.toCsvRow()}\n$answer")
    }

    private fun batteryCelsius(): Double? =
        ContextCompat
            .registerReceiver(
                getApplication(),
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)
            ?.takeIf { it >= 0 }
            ?.let { it / 10.0 }

    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                // The lab reports every failure of the native runtimes instead of crashing; it is the measurement.
                report("Fehler: ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                busy = false
            }
        }
    }

    private suspend fun report(line: String) =
        withContext(Dispatchers.Main) {
            Log.i("LlmLab", line)
            log.add(0, line)
        }
}
