plugins {
    alias(libs.plugins.dlrg.android.library)
    alias(libs.plugins.dlrg.hilt)
}

dependencies {
    api(projects.core.domain)
    api(projects.core.security)
    implementation(libs.anthropic.java)
    testImplementation(libs.okhttp.mockwebserver)
}
