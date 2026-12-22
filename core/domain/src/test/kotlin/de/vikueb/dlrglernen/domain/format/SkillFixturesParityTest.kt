package de.vikueb.dlrglernen.domain.format

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.io.File

/**
 * The golden deck files of the Claude skill (`skills/fixtures`, TODO 5b.5): the app's reader must report exactly the
 * errors listed in `expected.json`, in order. The skill's check script (`skills/dlrg-lernsatz/scripts/check_deck.py`)
 * is tested against the same list, so a failure here means the script and the import no longer apply the same rules.
 */
class SkillFixturesParityTest {
    private val directory = File(checkNotNull(System.getProperty("skillFixtures")))
    private val format = DeckFormat()

    @Test
    fun importReportsTheExpectedErrorsForEveryFixture() {
        val cases = appCases()
        val expected = cases.associate { case -> case.file() to case.expectedErrors() }
        val actual = cases.associate { case -> case.file() to errors(File(directory, case.file()).readText()) }

        assertThat(expected).isNotEmpty()
        assertThat(actual).containsExactlyEntriesIn(expected)
    }

    @Test
    fun everyFixtureIsListed() {
        val listed = cases().map { it.file() }
        val files = directory.listFiles { file -> file.extension == "json" && file.name != "expected.json" }.orEmpty().map { it.name }

        assertThat(listed).containsExactlyElementsIn(files)
    }

    private fun errors(json: String): List<List<String>> =
        when (val result = format.decode(json)) {
            is DeckParseResult.Success -> emptyList()
            is DeckParseResult.Failure -> result.errors.map { listOf(it.path, it.code.name) }
        }

    /** Cases marked `"app": false` show a known divergence in which only the script is stricter. */
    private fun appCases() = cases().filter { it["app"]?.jsonPrimitive?.booleanOrNull != false }

    private fun cases(): List<JsonObject> =
        Json
            .parseToJsonElement(File(directory, "expected.json").readText())
            .jsonObject
            .getValue("cases")
            .jsonArray
            .map { it.jsonObject }

    private fun JsonObject.file() = getValue("file").jsonPrimitive.content

    private fun JsonObject.expectedErrors() =
        getValue("errors").jsonArray.map { error -> error.jsonArray.map { part -> part.jsonPrimitive.content } }
}
