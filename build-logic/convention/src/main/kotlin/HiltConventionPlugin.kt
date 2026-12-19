import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

class HiltConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply(pluginId("ksp"))
            pluginManager.apply(pluginId("hilt"))
            dependencies {
                add("implementation", lib("hilt-android"))
                add("ksp", lib("hilt-compiler"))
                add("testImplementation", lib("hilt-android-testing"))
                add("kspTest", lib("hilt-compiler"))
            }
        }
}
