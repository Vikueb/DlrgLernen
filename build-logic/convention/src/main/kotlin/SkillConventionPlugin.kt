import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.FileCollection
import org.gradle.api.plugins.BasePlugin
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskProvider
import org.gradle.kotlin.dsl.register

/**
 * Checks the Claude skill in `skills/` (TODO 5b.5, docs/design/skill-deck-creation.md) as part of `check`:
 * `checkSkillDrift` fails if the generated references or the ZIP differ from a fresh `scripts/build_skill.py` run,
 * `checkSkill` runs the Python tests (golden fixtures, skill rules, command line). Applied to the root project; needs
 * Python 3 (standard library only): `python3`, `python` or `py -3` on the path, or `-Pdlrg.python=<path>`.
 */
class SkillConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            // Gives the root project `check` and `build`, so `./gradlew build` runs the skill checks.
            pluginManager.apply(BasePlugin::class.java)
            val sources = skillSources()
            // Looked up once, and only when a skill check is part of the task graph.
            val python = lazy { findPython() }
            val drift = pythonCheck("checkSkillDrift", python, sources, "scripts/build_skill.py", "--check")
            val tests = pythonCheck("checkSkill", python, sources, "-m", "unittest", "discover", "-s", "skills/tests")
            tests.configure { dependsOn(drift) }
            tasks.named("check") { dependsOn(tests) }
        }
    }

    /** Everything the generated skill files, the ZIP and the Python tests depend on. */
    private fun Project.skillSources(): FileCollection =
        files(
            fileTree("skills") { exclude("**/__pycache__/**") },
            "scripts/build_skill.py",
            "core/ai/src/main/resources/de/vikueb/dlrglernen/ai/generation-rules.md",
            "core/ai/src/main/resources/de/vikueb/dlrglernen/ai/card-mix-rules.txt",
            "core/domain/src/main/kotlin/de/vikueb/dlrglernen/domain/generation/CardMix.kt",
            "app/src/main/res/values/strings.xml",
            "docs/deck-format.schema.json",
            fileTree("app/src/main/assets/decks") { include("*.json") },
        )

    private fun Project.findPython(): PythonCommand {
        val explicit = providers.gradleProperty("dlrg.python").orNull
        return findPython3(versionOf = { pythonVersion(it) }, explicit = explicit)
            ?: throw GradleException(
                if (explicit != null) {
                    "dlrg.python=$explicit does not run Python 3."
                } else {
                    "Python 3 not found as python3, python or py -3. Install it or pass -Pdlrg.python=<path>."
                },
            )
    }

    /** The `--version` output of [command], or null if it cannot be started. */
    private fun Project.pythonVersion(command: List<String>): String? =
        try {
            providers
                .exec {
                    commandLine(command + "--version")
                    isIgnoreExitValue = true
                }.standardOutput.asText
                .get()
        } catch (_: Exception) {
            // A missing executable fails at start; which exception type that is, is internal to Gradle.
            null
        }

    private fun Project.pythonCheck(
        name: String,
        python: Lazy<PythonCommand>,
        sources: FileCollection,
        vararg arguments: String,
    ): TaskProvider<Exec> {
        val marker = layout.buildDirectory.file("skill/$name.ok")
        return tasks.register<Exec>(name) {
            group = "verification"
            description = "Checks the Claude skill in skills/ with Python 3 ${arguments.joinToString(" ")}."
            inputs.files(sources).withPathSensitivity(PathSensitivity.RELATIVE)
            // Another Python may parse or count differently (e.g. Unicode tables), so its version is an input too.
            inputs.property("python3", python.value.version)
            outputs.file(marker)
            workingDir = rootDir
            // -I: isolated (no user site-packages or environment), -B: no __pycache__ in the source tree.
            commandLine(python.value.command + listOf("-I", "-B") + arguments)
            doLast { marker.get().asFile.writeText("ok\n") }
        }
    }
}
