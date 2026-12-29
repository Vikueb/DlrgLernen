/** A command that starts Python 3, e.g. `[py, -3]`, and the version it reported (`Python 3.12.3`). */
data class PythonCommand(
    val command: List<String>,
    val version: String,
)

/** Linux and macOS ship `python3`; on Windows it may be missing or only the Microsoft Store stub. */
private val defaultCandidates = listOf(listOf("python3"), listOf("python"), listOf("py", "-3"))

/**
 * The first command whose `--version` output (from [versionOf]; null if it cannot run) names Python 3. An [explicit]
 * command (Gradle property `dlrg.python`) is the only candidate, so a wrong path fails instead of being bypassed.
 */
fun findPython3(
    versionOf: (List<String>) -> String?,
    explicit: String? = null,
): PythonCommand? =
    (explicit?.let { listOf(listOf(it)) } ?: defaultCandidates)
        .asSequence()
        .mapNotNull { command -> versionOf(command)?.trim()?.let { PythonCommand(command, it) } }
        .firstOrNull { it.version.startsWith("Python 3.") }
