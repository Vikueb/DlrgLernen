plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.kover)
    alias(libs.plugins.spotless)
    alias(libs.plugins.dlrg.skill)
}

spotless {
    kotlin {
        target("**/*.kt")
        targetExclude("**/build/**")
        ktlint(libs.versions.ktlint.get())
    }
    kotlinGradle {
        target("**/*.gradle.kts")
        targetExclude("**/build/**")
        ktlint(libs.versions.ktlint.get())
    }
}

// The convention plugins live in an included build, whose tests `./gradlew build` would not run otherwise.
tasks.named("check") { dependsOn(gradle.includedBuild("build-logic").task(":convention:check")) }

dependencies {
    // The prototype lab (:lab:llm) wraps native model runtimes that only run on a phone; its pure parts have unit
    // tests, but it is not counted towards the app's coverage gate.
    subprojects.filter { it.buildFile.exists() && !it.path.startsWith(":lab") }.forEach { kover(it) }
}

kover.reports {
    filters.excludes {
        // Framework entry points and generated code are covered by smoke tests, not unit tests.
        classes(
            "*.DlrgLernenApp",
            "*.MainActivity",
            "*Hilt_*",
            "*_Factory*",
            "*Module_*Factory",
            "*_HiltModules*",
            "*ComposableSingletons*",
            "*.BuildConfig",
        )
        // Room-generated DAO and database implementations; the queries are tested through the repositories.
        classes("*_Impl", "*_Impl$*")
        packages("hilt_aggregated_deps", "dagger.hilt.internal.*")
        annotatedBy("androidx.compose.ui.tooling.preview.Preview", "*.LightDarkPreviews", "dagger.Module")
        // Needs the Android Keystore, which Robolectric lacks; the logic on top is tested with in-memory keysets.
        classes("*.AndroidKeystoreMasterKey")
    }
    verify.rule { minBound(80) }
}
