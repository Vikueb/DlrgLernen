plugins {
    alias(libs.plugins.dlrg.android.library)
    alias(libs.plugins.dlrg.hilt)
}

android.defaultConfig.consumerProguardFiles("consumer-rules.pro")

dependencies {
    api(projects.core.domain)
    api(projects.core.security)
    implementation(libs.anthropic.java)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.okhttp.mockwebserver)
}
