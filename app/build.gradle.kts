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
    buildFeatures.buildConfig = true
}

dependencies {
    implementation(projects.core.data)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.timber)
}
