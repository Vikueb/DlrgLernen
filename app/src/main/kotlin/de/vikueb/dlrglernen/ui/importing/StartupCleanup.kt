package de.vikueb.dlrglernen.ui.importing

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import de.vikueb.dlrglernen.data.di.ApplicationScope
import de.vikueb.dlrglernen.domain.generation.UploadCleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Removes what an interrupted card generation left behind, once per app start: private PDF copies in the cache
 * and documents still uploaded at the AI provider (only with an API key; the cleaner never throws).
 */
class StartupCleanup
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val uploads: UploadCleaner,
        @param:ApplicationScope private val scope: CoroutineScope,
    ) {
        fun start() {
            scope.launch {
                clearImportCopies(context.cacheDir)
                uploads.clean()
            }
        }
    }
