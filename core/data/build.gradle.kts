plugins {
    alias(libs.plugins.dlrg.android.library)
    alias(libs.plugins.dlrg.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.room)
}

room {
    schemaDirectory("$projectDir/schemas")
}

// MigrationTestHelper reads the exported schemas from the assets of the (Robolectric) unit tests.
android.sourceSets.named("test") { assets.directories.add("$projectDir/schemas") }

dependencies {
    api(projects.core.domain)
    api(projects.core.security)
    implementation(libs.androidx.core.ktx)
    implementation(libs.datastore.preferences)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.sqlcipher)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.timber)
    implementation(libs.okhttp) // update check (F.23)
    testImplementation(libs.room.testing)
    testImplementation(libs.okhttp.mockwebserver)
}
