package de.vikueb.dlrglernen.bundled

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import de.vikueb.dlrglernen.data.bundled.AssetDeckSource
import de.vikueb.dlrglernen.domain.format.DeckFormat
import de.vikueb.dlrglernen.domain.format.DeckParseResult
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.domain.model.ImportedDeck
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BundledDeckAssetsTest {
    @Test
    fun everyBundledDeckDecodesWithAUniqueId() =
        runTest {
            assertThat(bundledDecks().map { it.id }).containsNoDuplicates()
        }

    /** An unknown category silently falls back to "Sonstiges"; bundled decks must name a real one. */
    @Test
    fun everyBundledDeckNamesItsCategory() =
        runTest {
            bundledDecks().forEach { assertWithMessage("deck ${it.id.value}").that(it.category).isNotEqualTo(DeckCategory.SONSTIGES) }
        }

    @Test
    fun everyBundledFlagWithAReferenceLinksToItsSource() =
        runTest {
            val flags = bundledDecks().flatMap { it.cards }.flatMap { card -> card.contentFlags.map { card.id to it } }

            assertThat(flags).isNotEmpty()
            flags.filter { it.second.reference != null }.forEach { (id, flag) ->
                assertWithMessage("flag of card ${id.value}").that(flag.links).isNotEmpty()
            }
        }

    private suspend fun TestScope.bundledDecks(): List<ImportedDeck> {
        val assets = ApplicationProvider.getApplicationContext<Context>().assets
        val files = AssetDeckSource(assets, StandardTestDispatcher(testScheduler)).files()
        assertThat(files).isNotEmpty()
        return files.map { file ->
            val result = DeckFormat().decode(file.json)
            assertThat(result).isInstanceOf(DeckParseResult.Success::class.java)
            (result as DeckParseResult.Success).deck
        }
    }
}
