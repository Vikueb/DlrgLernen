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
 * `python3` (standard library only) on the path.
 */
class SkillConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            // Gives the root project `check` and `build`, so `./gradlew build` runs the skill checks.
            pluginManager.apply(BasePlugin::class.java)
            val sources = skillSources()
            val drift = pythonCheck("checkSkillDrift", sources, "scripts/build_skill.py", "--check")
            val tests = pythonCheck("checkSkill", sources, "-m", "unittest", "discover", "-s", "skills/tests")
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

    private fun Project.pythonCheck(
        name: String,
        sources: FileCollection,
        vararg arguments: String,
    ): TaskProvider<Exec> {
        val marker = layout.buildDirectory.file("skill/$name.ok")
        return tasks.register<Exec>(name) {
            group = "verification"
            description = "Checks the Claude skill in skills/ with python3 ${arguments.joinToString(" ")}."
            inputs.files(sources).withPathSensitivity(PathSensitivity.RELATIVE)
            // Another Python may parse or count differently (e.g. Unicode tables), so its version is an input too.
            inputs.property(
                "python3",
                providers
                    .exec { commandLine("python3", "--version") }
                    .standardOutput.asText
                    .map(String::trim),
            )
            outputs.file(marker)
            workingDir = rootDir
            // -I: isolated (no user site-packages or environment), -B: no __pycache__ in the source tree.
            commandLine("python3", "-I", "-B", *arguments)
            doLast { marker.get().asFile.writeText("ok\n") }
        }
    }
}
