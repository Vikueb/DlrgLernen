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
                // 64-bit only: LiteRT-LM (on-device model) has no 32-bit library, and 32-bit Android phones are rare.
                // Saves ~13 MB of unused native code (docs/design/phase9-on-device.md, § 5).
                defaultConfig.ndk.abiFilters += setOf("arm64-v8a", "x86_64")
                configureReleaseSigning(this)
                configureDeviceCheck(this)
            }
            bundlePrivacyNotice()
        }
}
