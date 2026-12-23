plugins {
    alias(libs.plugins.dlrg.android.application)
    alias(libs.plugins.dlrg.compose)
    alias(libs.plugins.dlrg.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "de.vikueb.dlrglernen"
    defaultConfig {
        applicationId = "de.vikueb.dlrglernen"
        // versionCode/versionName: build-logic AppVersion; release signing: build-logic configureReleaseSigning.
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures.buildConfig = true
    // The device test of the PDF text reader uses the real San A handbook; it is only in the test APK, never in the app.
    // The PDF is not in Git (DLRG copyright): without it locally, the folder is missing and the test is skipped.
    sourceSets.named("androidTest") { assets.directories.add(rootProject.file("material/sanitaetswesen/san-a").path) }
}

// Screenshot tests (src/testDebug/.../screenshots) render on the JVM; the references double as README images.
roborazzi {
    outputDir.set(rootProject.file("docs/screenshots"))
}

dependencies {
    implementation(projects.core.data)
    implementation(projects.core.ai)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.timber)
    testDebugImplementation(libs.roborazzi)
    testDebugImplementation(libs.roborazzi.compose)
    testDebugImplementation(libs.roborazzi.accessibility.check)
}
