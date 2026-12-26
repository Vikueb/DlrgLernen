// Prototype (docs/TODO.md, phase 9): measures on-device models on a real phone. A separate app with its own
// application ID, so it installs next to DLRG Lernen without touching its data. Not part of a release.
plugins {
    alias(libs.plugins.dlrg.android.application)
    alias(libs.plugins.dlrg.compose)
}

android {
    namespace = "de.vikueb.dlrglernen.lab"
    defaultConfig.applicationId = "de.vikueb.dlrglernen.llmlab"
    // The quality check (9.4) uses cards of the app's bundled San A deck.
    sourceSets.named("main") { assets.directories.add(rootProject.file("app/src/main/assets/decks").path) }
}

dependencies {
    implementation(projects.core.ai)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.litertlm.android)
    implementation(libs.mlkit.genai.prompt)
}
