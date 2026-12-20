import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmCompilerOptions
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

internal object BuildConfig {
    const val COMPILE_SDK = 37
    const val COMPILE_SDK_MINOR = 1
    const val MIN_SDK = 26
    val javaVersion = JavaVersion.VERSION_17
}

/** Shared Kotlin compiler settings for every module (Android and JVM). */
internal fun Project.configureKotlin() {
    tasks.withType(KotlinCompilationTask::class.java).configureEach {
        compilerOptions {
            allWarningsAsErrors.set(true)
            if (this is KotlinJvmCompilerOptions) jvmTarget.set(JvmTarget.fromTarget(BuildConfig.javaVersion.toString()))
        }
    }
    configureUnitTestDependencies()
    pluginManager.apply(pluginId("kover"))
    // Robolectric test JVMs are memory hungry; keep one bounded fork per module.
    tasks.withType(Test::class.java).configureEach {
        maxHeapSize = "1g"
        maxParallelForks = 1
    }
}

/** Shared Android settings for application and library modules. */
internal fun Project.configureAndroid(android: CommonExtension) {
    android.apply {
        compileSdk = BuildConfig.COMPILE_SDK
        compileSdkMinor = BuildConfig.COMPILE_SDK_MINOR
        defaultConfig.minSdk = BuildConfig.MIN_SDK
        defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        compileOptions.sourceCompatibility = BuildConfig.javaVersion
        compileOptions.targetCompatibility = BuildConfig.javaVersion
        testOptions.unitTests.isIncludeAndroidResources = true
        lint.apply {
            warningsAsErrors = true
            abortOnError = true
            disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
        }
    }
    configureKotlin()
    dependencies {
        add("testImplementation", lib("robolectric"))
        add("testImplementation", lib("androidx-test-core"))
        // Instrumented tests are run on an emulator on demand (not in CI).
        listOf("androidx-test-runner", "androidx-test-ext-junit", "androidx-test-core", "truth").forEach {
            add("androidTestImplementation", lib(it))
        }
    }
}

private fun Project.configureUnitTestDependencies() =
    dependencies {
        listOf("junit", "truth", "mockk", "turbine", "kotlinx-coroutines-test").forEach {
            add("testImplementation", lib(it))
        }
    }
