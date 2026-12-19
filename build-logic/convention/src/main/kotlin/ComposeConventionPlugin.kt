import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

class ComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply(pluginId("compose-compiler"))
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
