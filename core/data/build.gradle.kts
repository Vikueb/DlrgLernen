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
    implementation(projects.core.security)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.sqlcipher)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.room.testing)
}
