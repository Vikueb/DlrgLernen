import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Project

/**
 * The app version, set only here. The versionCode follows from the versionName: major * 10 000 + minor * 100 + patch
 * (minor and patch stay below 100), so every release raises it.
 */
internal object AppVersion {
    const val NAME = "0.6.1"

    val code: Int =
        NAME.split('.').map(String::toInt).let { (major, minor, patch) ->
            require(minor < 100 && patch < 100) { "minor and patch must stay below 100: $NAME" }
            major * 10_000 + minor * 100 + patch
        }
}

/**
 * Signs release builds with the upload keystore when CI provides it through environment variables
 * (`DLRG_KEYSTORE_FILE`, `DLRG_KEYSTORE_PASSWORD`, `DLRG_KEY_ALIAS`, `DLRG_KEY_PASSWORD`). Without
 * `DLRG_KEYSTORE_FILE` the release APK stays unsigned; secrets never live in the repository.
 */
internal fun Project.configureReleaseSigning(android: ApplicationExtension) {
    fun env(name: String) = providers.environmentVariable(name).orNull?.takeIf(String::isNotBlank)

    fun required(name: String) = checkNotNull(env(name)) { "$name is missing while DLRG_KEYSTORE_FILE is set" }
    val keystore = env("DLRG_KEYSTORE_FILE") ?: return
    val signing =
        android.signingConfigs.create("release") {
            storeFile = file(keystore)
            storePassword = required("DLRG_KEYSTORE_PASSWORD")
            keyAlias = required("DLRG_KEY_ALIAS")
            keyPassword = required("DLRG_KEY_PASSWORD")
        }
    android.buildTypes.getByName("release").signingConfig = signing
}

/**
 * `-Pdlrg.deviceCheck`: the release build (R8 as shipped) for a test on a phone that has the real app installed. It
 * gets its own package (`.check`), the debug signature and `debuggable` (for `run-as`), so it installs next to the real
 * app and leaves its data alone. Its launcher icon and name say "Test" (F.30). Never for a published build.
 */
internal fun Project.configureDeviceCheck(android: ApplicationExtension) {
    if (!providers.gradleProperty("dlrg.deviceCheck").isPresent) return
    android.buildTypes.getByName("release") {
        applicationIdSuffix = ".check"
        versionNameSuffix = "-check"
        isDebuggable = true
        signingConfig = android.signingConfigs.getByName("debug")
    }
    android.sourceSets.getByName("release") {
        res.directories.add(file("src/deviceCheck/res").path)
        res.directories.add(rootProject.file("art/test-icon/res").path)
    }
}
