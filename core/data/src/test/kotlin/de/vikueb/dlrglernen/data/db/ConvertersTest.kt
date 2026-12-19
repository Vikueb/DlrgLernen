package de.vikueb.dlrglernen.data.db

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.MultipleChoice
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.QuestionAnswer
import org.junit.Test
import java.time.Instant

class ConvertersTest {
    private val converters = Converters()

    @Test
    fun roundTripsQuestionAnswerContent() {
        val content = QuestionAnswer("Wie tief drücken?", "5–6 cm\nmittig")

        assertThat(converters.toContent(converters.fromContent(content))).isEqualTo(content)
    }

    @Test
    fun roundTripsMultipleChoiceContentWithAndWithoutExplanation() {
        listOf(
            MultipleChoice("Notruf?", listOf("110", "112"), setOf(1), "EU-weit"),
            MultipleChoice("Notruf?", listOf("110", "112", "116117"), setOf(0, 1)),
        ).forEach { assertThat(converters.toContent(converters.fromContent(it))).isEqualTo(it) }
    }

    @Test
    fun roundTripsTagsAndFlags() {
        val tags = listOf("HLW", "Kinder")
        val flags =
            listOf(
                ContentFlag(ContentFlag.Severity.WARNING, "Aktuell 5–6 cm.", Provenance.AI, "ERC 2025"),
                ContentFlag(ContentFlag.Severity.INFO, "Hinweis", Provenance.USER),
            )

        assertThat(converters.toTags(converters.fromTags(tags))).isEqualTo(tags)
        assertThat(converters.toFlags(converters.fromFlags(flags))).isEqualTo(flags)
    }

    @Test
    fun storesInstantsAsEpochMillis() {
        val instant = Instant.parse("2026-12-19T10:15:30.123Z")

        assertThat(converters.fromInstant(instant)).isEqualTo(instant.toEpochMilli())
        assertThat(converters.toInstant(instant.toEpochMilli())).isEqualTo(instant)
    }
}
