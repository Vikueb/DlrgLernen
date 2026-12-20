import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension

class ComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply(pluginId("compose-compiler"))
            extensions.configure<ComposeCompilerGradlePluginExtension> {
                stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("compose_stability.conf"))
            }
            dependencies {
                val bom = platform(lib("compose-bom"))
                add("implementation", bom)
                add("testImplementation", bom)
                listOf("compose-ui", "compose-material3", "compose-ui-tooling-preview").forEach { add("implementation", lib(it)) }
                add("debugImplementation", lib("compose-ui-tooling"))
                add("debugImplementation", lib("compose-ui-test-manifest"))
                add("testImplementation", lib("compose-ui-test-junit4"))
            }
        }
}
