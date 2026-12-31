// Prototype (docs/TODO.md, phase 9): measures on-device models on a real phone. A separate app with its own
// application ID, so it installs next to DLRG Lernen without touching its data. Not part of a release.
plugins {
    alias(libs.plugins.dlrg.android.application)
    alias(libs.plugins.dlrg.compose)
}

android {
    namespace = "de.vikueb.dlrglernen.lab"
    defaultConfig.applicationId = "de.vikueb.dlrglernen.llmlab"
    // The "Test" label of the launcher icon, shared with the device check build of the app.
    sourceSets.named("main") { res.directories.add(rootProject.file("art/test-icon/res").path) }
}

dependencies {
    implementation(projects.core.ai)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.litertlm.android)
    implementation(libs.mlkit.genai.prompt)
}
