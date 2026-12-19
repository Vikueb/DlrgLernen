package de.vikueb.dlrglernen.bundled

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.data.bundled.AssetDeckSource
import de.vikueb.dlrglernen.domain.format.DeckFormat
import de.vikueb.dlrglernen.domain.format.DeckParseResult
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BundledDeckAssetsTest {
    @Test
    fun everyBundledDeckDecodesWithAUniqueId() =
        runTest {
            val assets = ApplicationProvider.getApplicationContext<Context>().assets
            val files = AssetDeckSource(assets, StandardTestDispatcher(testScheduler)).files()

            assertThat(files).isNotEmpty()
            val decks =
                files.map { file ->
                    val result = DeckFormat().decode(file.json)
                    assertThat(result).isInstanceOf(DeckParseResult.Success::class.java)
                    (result as DeckParseResult.Success).deck
                }
            assertThat(decks.map { it.id }).containsNoDuplicates()
        }
}
