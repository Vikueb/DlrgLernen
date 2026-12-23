plugins {
    alias(libs.plugins.dlrg.jvm.library)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)
    api(libs.kotlinx.coroutines.core)
}

tasks.named<Test>("test") {
    // DeckFormatSchemaTest checks the published JSON Schema against the limits in code.
    val schema = rootProject.file("docs/deck-format.schema.json")
    inputs.file(schema).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("deckSchema", schema.absolutePath)
}

tasks.named<Test>("test") {
    // SanAGoldenSetTest measures the document search on the San A handbook (text extracted at test time). The PDF is
    // not in Git (DLRG copyright), only on the maintainer's machine; inputs.files tolerates its absence, the test skips.
    val handbook = rootProject.file("material/sanitaetswesen/san-a/TeilnehmerunterlageSan_A_2021.pdf")
    inputs.files(handbook).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("sanAPdf", handbook.absolutePath)
}

tasks.named<Test>("test") {
    // SkillFixturesParityTest reads the golden deck files that the Claude skill's check script is tested against.
    val fixtures = rootProject.file("skills/fixtures")
    inputs.dir(fixtures).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("skillFixtures", fixtures.absolutePath)
}
