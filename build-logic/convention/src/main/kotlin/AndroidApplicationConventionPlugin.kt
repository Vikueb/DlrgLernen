import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            pluginManager.apply(pluginId("android-application"))
            extensions.configure<ApplicationExtension> {
                configureAndroid(this)
                defaultConfig.targetSdk = BuildConfig.COMPILE_SDK
                defaultConfig.versionCode = AppVersion.code
                defaultConfig.versionName = AppVersion.NAME
                configureReleaseSigning(this)
                configureDeviceCheck(this)
            }
            bundlePrivacyNotice()
        }
}
