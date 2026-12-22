plugins {
    alias(libs.plugins.dlrg.android.library)
    alias(libs.plugins.dlrg.hilt)
}

dependencies {
    api(projects.core.domain)
    api(libs.kotlinx.coroutines.core)
    implementation(libs.tink.android)
    implementation(libs.datastore.preferences)
}
