package de.vikueb.dlrglernen.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.vikueb.dlrglernen.BuildConfig
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.ui.decks.DecksScreen
import de.vikueb.dlrglernen.ui.decks.DecksViewModel
import de.vikueb.dlrglernen.ui.settings.SettingsScreen
import de.vikueb.dlrglernen.ui.stats.StatsScreen
import de.vikueb.dlrglernen.ui.study.StudyScreen
import de.vikueb.dlrglernen.ui.study.StudyViewModel

/** The content of each destination; replaced in navigation tests so they run without Hilt. */
interface AppScreens {
    @Composable
    fun Decks(onStudy: (DeckId) -> Unit)

    @Composable
    fun Study(
        deckId: String,
        onBack: () -> Unit,
    )

    @Composable
    fun Stats()

    @Composable
    fun Settings()
}

/** The real screens with their Hilt view models. */
object HiltAppScreens : AppScreens {
    @Composable
    override fun Decks(onStudy: (DeckId) -> Unit) {
        val viewModel: DecksViewModel = hiltViewModel()
        val state by viewModel.state.collectAsStateWithLifecycle()
        LifecycleResumeEffect(viewModel) {
            viewModel.refresh()
            onPauseOrDispose {}
        }
        DecksScreen(state, onStudy, onBrowse = null, onAcknowledgeKeyLoss = viewModel::acknowledgeKeyLoss)
    }

    @Composable
    override fun Study(
        deckId: String,
        onBack: () -> Unit,
    ) {
        val viewModel = hiltViewModel<StudyViewModel, StudyViewModel.Factory> { it.create(deckId) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        StudyScreen(state, viewModel, onBack)
    }

    @Composable
    override fun Stats() = StatsScreen()

    @Composable
    override fun Settings() = SettingsScreen(BuildConfig.VERSION_NAME)
}
