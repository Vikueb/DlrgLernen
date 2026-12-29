pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    // Downloads JDK 21 for the Gradle daemon (gradle/gradle-daemon-jvm.properties) when none is installed, also in
    // IntelliJ. The version catalog is not available here, so the version is written out.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "DlrgLernen"
include(":app", ":core:domain", ":core:data", ":core:ai", ":core:security")
include(":lab:llm") // prototype, docs/TODO.md phase 9
