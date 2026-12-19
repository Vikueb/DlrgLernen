import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply(pluginId("android-library"))
            extensions.configure<LibraryExtension> {
                configureAndroid(this)
                namespace = "de.vikueb.dlrglernen." + path.removePrefix(":").replace(':', '.')
            }
        }
}
