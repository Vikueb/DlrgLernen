plugins {
    alias(libs.plugins.dlrg.android.application)
    alias(libs.plugins.dlrg.compose)
    alias(libs.plugins.dlrg.hilt)
    alias(libs.plugins.kotlin.serialization)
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
}
