package de.vikueb.dlrglernen.lab

import java.util.Locale

/** The columns of [RunMetrics.toCsvRow], the first line of `results.csv`. */
const val CSV_HEADER =
    "engine,question,load_s,first_token_s,prefill_tokens,prefill_tok_s,decode_tokens,decode_tok_s,peak_mb,battery_c"

/** One measured answer of an on-device model. */
data class RunMetrics(
    val engine: String,
    val question: Int,
    val loadSeconds: Double,
    val firstTokenSeconds: Double,
    val prefillTokens: Int,
    val prefillPerSecond: Double,
    val decodeTokens: Int,
    val decodePerSecond: Double,
    val peakMemoryMb: Int?,
    val batteryCelsius: Double?,
)

fun RunMetrics.toCsvRow(): String =
    listOf(
        engine,
        question,
        loadSeconds.oneDecimal(),
        firstTokenSeconds.oneDecimal(),
        prefillTokens,
        prefillPerSecond.oneDecimal(),
        decodeTokens,
        decodePerSecond.oneDecimal(),
        peakMemoryMb ?: "",
        batteryCelsius?.oneDecimal() ?: "",
    ).joinToString(",")

private fun Double.oneDecimal() = String.format(Locale.ROOT, "%.1f", this)

/** The peak resident memory (`VmHWM`) of a `/proc/<pid>/status` text in megabytes, or null if it is missing. */
fun peakResidentMb(procStatus: String): Int? =
    Regex("""^VmHWM:\s*(\d+)\s*kB""", RegexOption.MULTILINE)
        .find(procStatus)
        ?.groupValues
        ?.get(1)
        ?.toLong()
        ?.let { (it / 1024).toInt() }

/** The label of an ML Kit `FeatureStatus` value. */
fun nanoStatusLabel(status: Int): String =
    when (status) {
        0 -> "nicht verfügbar"
        1 -> "herunterladbar"
        2 -> "wird geladen"
        3 -> "verfügbar"
        else -> "unbekannt ($status)"
    }
