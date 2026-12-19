plugins {
    alias(libs.plugins.dlrg.android.application)
    alias(libs.plugins.dlrg.compose)
    alias(libs.plugins.dlrg.hilt)
}

android {
    namespace = "de.vikueb.dlrglernen"
    defaultConfig {
        applicationId = "de.vikueb.dlrglernen"
        versionCode = 1
        versionName = "0.1.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures.buildConfig = false
}

dependencies {
    implementation(projects.core.domain)
    implementation(projects.core.data)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
}
