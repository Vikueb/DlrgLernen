plugins {
    alias(libs.plugins.dlrg.jvm.library)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
}

tasks.named<Test>("test") {
    // DeckFormatSchemaTest checks the published JSON Schema against the limits in code.
    val schema = rootProject.file("docs/deck-format.schema.json")
    inputs.file(schema).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("deckSchema", schema.absolutePath)
}
