package de.vikueb.dlrglernen.data.bundled

import android.content.res.AssetManager
import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.bundled.BundledDeckFile
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AssetDeckSourceTest {
    private val assets = mockk<AssetManager>()

    @Test
    fun readsTheJsonFilesOfTheDecksFolderInNameOrder() =
        runTest {
            every { assets.list("decks") } returns arrayOf("b.json", "README.md", "a.json")
            every { assets.open("decks/a.json") } answers { "{\"a\": \"ä\"}".byteInputStream() }
            every { assets.open("decks/b.json") } answers { "{}".byteInputStream() }

            val files = AssetDeckSource(assets, StandardTestDispatcher(testScheduler)).files()

            assertThat(files).containsExactly(BundledDeckFile("a.json", "{\"a\": \"ä\"}"), BundledDeckFile("b.json", "{}")).inOrder()
        }

    @Test
    fun hasNoFilesWithoutADecksFolder() =
        runTest {
            every { assets.list("decks") } returns null

            assertThat(AssetDeckSource(assets, StandardTestDispatcher(testScheduler)).files()).isEmpty()
        }
}
