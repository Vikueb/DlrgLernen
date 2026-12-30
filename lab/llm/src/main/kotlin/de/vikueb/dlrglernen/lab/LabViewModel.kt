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
import de.vikueb.dlrglernen.domain.document.Bm25Index
import de.vikueb.dlrglernen.domain.document.passageQuery
import de.vikueb.dlrglernen.domain.document.selectPassages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The file of the model named `e2b` (default) or `e4b`, pushed by `adb push` into the app's external files folder. */
fun modelFile(name: String?) = if (name == "e4b") "gemma-4-E4B-it.litertlm" else "gemma-4-E2B-it.litertlm"

/** Runs the probes and measurements and writes them to `results.csv` and `answers.md` next to the model. */
class LabViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val folder = checkNotNull(application.getExternalFilesDir(null))
    val log = mutableStateListOf<String>()
    var busy by mutableStateOf(false)
        private set

    fun checkNano() = work { report(probeNano()) }

    /** Speed: the three short questions of [LAB_QUESTIONS] on the [gpu] or the CPU. */
    fun measureGemma(
        gpu: Boolean,
        model: String? = null,
    ) = withGemma(gpu, model) { runner, engine, loadSeconds ->
        LAB_QUESTIONS.forEachIndexed { index, question ->
            val prompt = LabPrompt(SYSTEM_INSTRUCTION, question)
            record("results", measure(runner, prompt, engine, index + 1, loadSeconds), question)
        }
    }

    /**
     * Quality (9.4): every item of [QUALITY_SET] with the app's chat prompt, once with the card only and once with
     * the passages the app would select from `san-a.txt` (pushed by adb, the text of the San A handbook), with the cards of
     * `san-a.json` (pushed by adb, too; the deck is not public). [local]
     * uses [LOCAL_SYSTEM] instead of the app's prompt; [passagesOnly] skips the mode "Nur Karte".
     */
    fun measureQuality(
        model: String? = null,
        local: Boolean = false,
        passagesOnly: Boolean = false,
    ) = withGemma(gpu = true, model) { runner, engine, loadSeconds ->
        val document = File(folder, "san-a.txt")
        if (!document.isFile) return@withGemma report("Unterlage fehlt: ${document.path}")
        val deckFile = File(folder, "san-a.json")
        if (!deckFile.isFile) return@withGemma report("Deck fehlt: ${deckFile.path}")
        val deck = sanADeck(deckFile.readText())
        val index = Bm25Index(documentPassages(document.readText()))
        QUALITY_SET.forEachIndexed { number, item ->
            val card = deck.cards.single { it.id.value == item.cardId }
            val passages = selectPassages(index, passageQuery(card, item.question, null))
            val modes = listOf("Karte" to emptyList(), "Stellen" to passages)
            (if (passagesOnly) modes.drop(1) else modes).forEach { (mode, sent) ->
                val build = if (local) ::localPrompt else ::qualityPrompt
                val prompt = build(card, deck.title, item.question, sent)
                val label = "$engine $mode" + if (local) " lokal" else ""
                val metrics = measure(runner, prompt, label, number + 1, loadSeconds)
                val heading = "${card.question}\n\nFrage: ${item.question}\n\nStellen: ${sent.joinToString { it.citation }}"
                record("quality", metrics, heading)
            }
        }
    }

    private fun withGemma(
        gpu: Boolean,
        modelName: String?,
        block: suspend (GemmaRunner, String, Double) -> Unit,
    ) = work {
        val engine = (if (modelName == "e4b") "E4B" else "E2B") + if (gpu) " GPU" else " CPU"
        val model = File(folder, modelFile(modelName))
        if (!model.isFile) return@work report("Modell fehlt: ${model.path}")
        withContext(Dispatchers.Default) {
            GemmaRunner(model.path, getApplication<Application>().cacheDir.path).use { runner ->
                report("$engine: lädt …")
                val loadSeconds = runner.load(gpu)
                report("$engine: geladen in ${"%.1f".format(loadSeconds)} s")
                block(runner, engine, loadSeconds)
            }
        }
    }

    private fun measure(
        runner: GemmaRunner,
        prompt: LabPrompt,
        engine: String,
        question: Int,
        loadSeconds: Double,
    ): Pair<RunMetrics, String> {
        val (answer, info) = runner.ask(prompt)
        val metrics =
            RunMetrics(
                engine = engine,
                question = question,
                loadSeconds = loadSeconds,
                firstTokenSeconds = info.timeToFirstTokenInSecond,
                prefillTokens = info.lastPrefillTokenCount,
                prefillPerSecond = info.lastPrefillTokensPerSecond,
                decodeTokens = info.lastDecodeTokenCount,
                decodePerSecond = info.lastDecodeTokensPerSecond,
                peakMemoryMb = peakResidentMb(File("/proc/self/status").readText()),
                batteryCelsius = batteryCelsius(),
            )
        return metrics to answer
    }

    /** Appends a measurement to `<name>.csv` and the answer to `<name>.md`. */
    private suspend fun record(
        name: String,
        measured: Pair<RunMetrics, String>,
        heading: String,
    ) {
        val (metrics, answer) = measured
        val results = File(folder, "$name.csv")
        if (!results.exists()) results.writeText("$CSV_HEADER\n")
        results.appendText("${metrics.toCsvRow()}\n")
        File(folder, "$name.md").appendText("## ${metrics.engine}, Frage ${metrics.question}\n\n$heading\n\n$answer\n\n")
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
