package de.vikueb.dlrglernen.data.bundled

import android.content.res.AssetManager
import de.vikueb.dlrglernen.domain.bundled.BundledDeckFile
import de.vikueb.dlrglernen.domain.bundled.BundledDeckSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** The `*.json` files in the `decks/` assets folder, in name order. */
class AssetDeckSource(
    private val assets: AssetManager,
    private val ioDispatcher: CoroutineDispatcher,
) : BundledDeckSource {
    override suspend fun files(): List<BundledDeckFile> =
        withContext(ioDispatcher) {
            assets
                .list(FOLDER)
                .orEmpty()
                .filter { it.endsWith(".json") }
                .sorted()
                .map { name -> BundledDeckFile(name, assets.open("$FOLDER/$name").use { it.readBytes().decodeToString() }) }
        }

    private companion object {
        const val FOLDER = "decks"
    }
}
