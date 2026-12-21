package de.vikueb.dlrglernen.domain.importing

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.model.Deck
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.domain.model.DeckSummary
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import de.vikueb.dlrglernen.domain.model.TextField
import org.junit.Test

class ImportTargetTest {
    private val sanA = DeckId("san-a")
    private val file = ImportedDeck(sanA, "San A", "", 2, emptyList())

    @Test
    fun aFreeIdIsImportedAsANewDeck() {
        assertThat(importTarget(file, stored = emptyList(), assetIds = listOf(DeckId("other")))).isEqualTo(ImportTarget.New)
    }

    @Test
    fun theIdOfAUserDeckLeadsToTheMerge() {
        val own = summary(Deck.Origin.USER)
        assertThat(importTarget(file, listOf(own), assetIds = emptyList())).isEqualTo(ImportTarget.Merge(own))
    }

    @Test
    fun theIdOfAStoredBundledDeckIsImportedAsACopyWithAMarkedTitle() {
        val target = importTarget(file, listOf(summary(Deck.Origin.BUNDLED)), assetIds = listOf(sanA))
        assertThat(target).isEqualTo(ImportTarget.Copy(DeckId("san-a-kopie"), "San A (Kopie)"))
    }

    @Test
    fun theIdOfAnAssetOnlyDeckIsImportedAsACopyToo() {
        val target = importTarget(file, stored = emptyList(), assetIds = listOf(sanA))
        assertThat(target).isEqualTo(ImportTarget.Copy(DeckId("san-a-kopie"), "San A"))
    }

    @Test
    fun aCopyIdSkipsReservedIds() {
        val target = importTarget(file, listOf(summary(Deck.Origin.BUNDLED, id = "san-a-kopie")), assetIds = listOf(sanA))
        assertThat((target as ImportTarget.Copy).id).isEqualTo(DeckId("san-a-kopie-2"))
    }

    @Test
    fun reservedIdsAreComparedIgnoringCase() {
        val upper = file.copy(id = DeckId("SAN-A"))
        assertThat(
            importTarget(upper, stored = emptyList(), assetIds = listOf(sanA)),
        ).isEqualTo(ImportTarget.Copy(DeckId("SAN-A-kopie"), "San A"))
        val target = importTarget(upper, listOf(summary(Deck.Origin.BUNDLED)), assetIds = listOf(sanA))
        assertThat(target).isEqualTo(ImportTarget.Copy(DeckId("SAN-A-kopie"), "San A (Kopie)"))
        // A user deck that differs only in case is not merged into, but its id stays taken.
        val own = summary(Deck.Origin.USER, id = "san-a")
        assertThat(
            importTarget(upper, listOf(own), assetIds = emptyList()),
        ).isEqualTo(ImportTarget.Copy(DeckId("SAN-A-kopie"), "San A (Kopie)"))
        assertThat(copyDeckId(DeckId("X"), setOf(DeckId("x-KOPIE")))).isEqualTo(DeckId("X-kopie-2"))
    }

    @Test
    fun copyDeckIdNumbersAndShortensToFitThePattern() {
        assertThat(copyDeckId(DeckId("x"), setOf(DeckId("x-kopie")))).isEqualTo(DeckId("x-kopie-2"))
        assertThat(copyDeckId(DeckId("x"), setOf(DeckId("x-kopie"), DeckId("x-kopie-2")))).isEqualTo(DeckId("x-kopie-3"))
        val long = DeckId("a".repeat(64))
        assertThat(copyDeckId(long, emptySet()).value).hasLength(64)
        assertThat(copyDeckId(long, setOf(copyDeckId(long, emptySet()))).value.length).isAtMost(64)
    }

    @Test
    fun copyTitleStaysWithinTheTitleLimit() {
        val title = "t".repeat(TextField.TITLE.maxLength)
        val copy = copyTitle(title)
        assertThat(copy).hasLength(TextField.TITLE.maxLength)
        assertThat(copy).endsWith(" (Kopie)")
    }

    @Test
    fun copyTitleNeverSplitsACharacter() {
        val limit = TextField.TITLE.maxLength - " (Kopie)".length
        val title = "t".repeat(limit - 1) + "🚑" + "t"
        assertThat(copyTitle(title)).isEqualTo("t".repeat(limit - 1) + " (Kopie)")
    }

    private fun summary(
        origin: Deck.Origin,
        id: String = "san-a",
    ) = DeckSummary(DeckId(id), "San A", "", origin, 1, 0)
}
