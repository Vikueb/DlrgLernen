package de.vikueb.dlrglernen.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.vikueb.dlrglernen.domain.model.CardId
import de.vikueb.dlrglernen.domain.model.DeckId
import de.vikueb.dlrglernen.ui.decks.DeckStart
import de.vikueb.dlrglernen.ui.navigation.AppScreens
import de.vikueb.dlrglernen.ui.navigation.ExamRoute
import de.vikueb.dlrglernen.ui.tutorial.ReportToTutorial
import de.vikueb.dlrglernen.ui.tutorial.StudyMoment
import de.vikueb.dlrglernen.ui.tutorial.TutorialTarget
import de.vikueb.dlrglernen.ui.tutorial.tutorialTarget

/** Every destination as plain text and buttons, for tests of the navigation. */
internal object FakeScreens : AppScreens {
    /** The deck list's import callback, as a file picker would call it. */
    var importFile: ((String) -> Unit)? = null

    @Composable
    override fun Decks(
        onStart: (DeckId, DeckStart) -> Unit,
        onBrowse: (DeckId) -> Unit,
        onOpenApiKey: () -> Unit,
        onImport: (String) -> Unit,
        onGenerate: (String) -> Unit,
        onDiscover: () -> Unit,
        onManageDocuments: (DeckId) -> Unit,
    ) = Column {
        importFile = onImport
        Button(onClick = onDiscover) { Text("discover") }
        Button(onClick = { onManageDocuments(DeckId("san-a")) }) { Text("manage documents") }
        Text("decks screen")
        Button(
            onClick = { onImport("content://docs/1") },
            modifier = Modifier.tutorialTarget(TutorialTarget.ADD_DECK),
        ) { Text("import file") }
        Button(onClick = { onGenerate("content://docs/9") }) { Text("generate file") }
        Button(onClick = {
            onStart(DeckId("san-a"), DeckStart.Study())
        }, modifier = Modifier.tutorialTarget(TutorialTarget.STUDY_BUTTON)) { Text("study san-a") }
        Button(onClick = { repeat(2) { onStart(DeckId("san-a"), DeckStart.Study()) } }) { Text("study san-a twice") }
        Button(onClick = { onStart(DeckId("san-a"), DeckStart.Study(multipleChoiceOnly = true)) }) { Text("study mc") }
        Button(onClick = { onStart(DeckId("san-a"), DeckStart.Practice(multipleChoiceOnly = true)) }) { Text("practise mc") }
        Button(onClick = { onStart(DeckId("san-a"), DeckStart.Exam(questions = 20, passPercent = 75)) }) { Text("exam") }
        Button(onClick = { onBrowse(DeckId("san-a")) }) { Text("browse san-a") }
        Button(onClick = onOpenApiKey) { Text("key from decks") }
    }

    @Composable
    override fun Study(
        deckId: String,
        multipleChoiceOnly: Boolean,
        onBack: () -> Unit,
        onOpenChat: (CardId) -> Unit,
    ) = Column {
        var moment by remember { mutableStateOf(StudyMoment.QUESTION) }
        ReportToTutorial(moment)
        Column(Modifier.tutorialTarget(TutorialTarget.STUDY_CARD)) {
            Button(onClick = { moment = StudyMoment.REVEALED }) { Text("reveal") }
            Button(onClick = { moment = StudyMoment.TURNED_BACK }) { Text("turn back") }
        }
        Button(
            onClick = { moment = StudyMoment.ANSWERED },
            modifier = Modifier.tutorialTarget(TutorialTarget.STUDY_ANSWERS),
        ) { Text("answer") }
        Text("studying $deckId" + if (multipleChoiceOnly) " mc" else "")
        Button(onClick = onBack) { Text("back") }
        Button(onClick = { onOpenChat(CardId("c1")) }) { Text("chat c1") }
    }

    @Composable
    override fun Practice(
        deckId: String,
        multipleChoiceOnly: Boolean,
        cardIds: List<CardId>,
        onBack: () -> Unit,
        onOpenChat: (CardId) -> Unit,
    ) = Column {
        Text("practising $deckId $multipleChoiceOnly ${cardIds.joinToString { it.value }}")
        Button(onClick = onBack) { Text("back") }
        Button(onClick = { onOpenChat(CardId("c1")) }) { Text("chat c1") }
    }

    @Composable
    override fun Exam(
        route: ExamRoute,
        onBack: () -> Unit,
        onPracticeWrong: (List<CardId>) -> Unit,
    ) = Column {
        Text("exam ${route.deckId} ${route.questions} ${route.passPercent}")
        Button(onClick = onBack) { Text("back") }
        Button(onClick = { onPracticeWrong(listOf(CardId("c1"), CardId("c2"))) }) { Text("practise wrong") }
    }

    @Composable
    override fun CardBrowser(
        deckId: String,
        onOpen: (CardId) -> Unit,
        onBack: () -> Unit,
    ) = Column {
        Text("browsing $deckId")
        Button(onClick = { onOpen(CardId("c1")) }) { Text("open c1") }
        Button(onClick = { repeat(2) { onOpen(CardId("c1")) } }) { Text("open c1 twice") }
        Button(onClick = onBack) { Text("back") }
    }

    @Composable
    override fun CardDetail(
        deckId: String,
        cardId: String,
        onBack: () -> Unit,
        onOpenChat: () -> Unit,
    ) = Column {
        Text("detail $deckId $cardId")
        Button(onClick = onOpenChat) { Text("chat from detail") }
    }

    @Composable
    override fun CardChat(
        deckId: String,
        cardId: String,
        onBack: () -> Unit,
        onOpenApiKey: () -> Unit,
        onOpenModelChoice: () -> Unit,
        onManageDocuments: () -> Unit,
    ) = Column {
        Text("chat $deckId $cardId")
        Button(onClick = onManageDocuments) { Text("documents from chat") }
        Button(onClick = onBack) { Text("back") }
        Button(onClick = onOpenApiKey) { Text("key from chat") }
        Button(onClick = onOpenModelChoice) { Text("models from chat") }
    }

    @Composable
    override fun Stats(onGoToDecks: () -> Unit) =
        Column {
            Text("stats screen")
            Button(onClick = onGoToDecks) { Text("to decks") }
        }

    @Composable
    override fun Settings(
        onOpenApiKey: () -> Unit,
        onOpenPrivacy: () -> Unit,
        onOpenOnDeviceModel: () -> Unit,
        onOpenUpdateGuide: () -> Unit,
        onStartTutorial: () -> Unit,
    ) = Column {
        Text("settings screen", Modifier.tutorialTarget(TutorialTarget.AI_PROVIDERS))
        Text("update switch", Modifier.tutorialTarget(TutorialTarget.UPDATE_CHECK))
        Button(onClick = onOpenApiKey, modifier = Modifier.tutorialTarget(TutorialTarget.API_KEY)) { Text("open key") }
        Button(onClick = onOpenPrivacy) { Text("open privacy") }
        Button(onClick = onOpenOnDeviceModel) { Text("open model") }
        Button(onClick = onOpenUpdateGuide, modifier = Modifier.tutorialTarget(TutorialTarget.UPDATE_GUIDE)) { Text("open update guide") }
        Button(onClick = onStartTutorial, modifier = Modifier.tutorialTarget(TutorialTarget.TUTORIAL)) { Text("start tutorial") }
    }

    @Composable
    override fun OnDeviceModel(onBack: () -> Unit) =
        Column {
            Text("model screen")
            Button(onClick = onBack) { Text("back") }
        }

    @Composable
    override fun Privacy(onBack: () -> Unit) =
        Column {
            Text("privacy screen")
            Button(onClick = onBack) { Text("back") }
        }

    @Composable
    override fun UpdateGuide(onBack: () -> Unit) =
        Column {
            Text("update guide")
            Button(onClick = onBack) { Text("back") }
        }

    @Composable
    override fun TrialCard(onBack: () -> Unit) =
        Column {
            Text("trial card")
            Button(onClick = onBack) { Text("back") }
        }

    @Composable
    override fun Catalog(onBack: () -> Unit) =
        Column {
            Text("catalog screen")
            Button(onClick = onBack) { Text("back") }
        }

    @Composable
    override fun DeckDocuments(
        deckId: String,
        onBack: () -> Unit,
    ) = Column {
        Text("documents of $deckId")
        Button(onClick = onBack) { Text("back") }
    }

    @Composable
    override fun Import(
        uri: String,
        onBack: () -> Unit,
        onDone: () -> Unit,
    ) = Column {
        Text("importing $uri")
        Button(onClick = onBack) { Text("back") }
        Button(onClick = { repeat(2) { onDone() } }) { Text("import done") }
    }

    @Composable
    override fun Generate(
        uri: String,
        onBack: () -> Unit,
        onDone: () -> Unit,
        onOpenApiKey: () -> Unit,
        onOpenModelChoice: () -> Unit,
    ) = Column {
        Text("generating $uri")
        Button(onClick = onBack) { Text("back") }
        Button(onClick = { repeat(2) { onDone() } }) { Text("generate done") }
        Button(onClick = onOpenApiKey) { Text("key from generate") }
        Button(onClick = onOpenModelChoice) { Text("models from generate") }
    }

    @Composable
    override fun ApiKey(onBack: () -> Unit) =
        Column {
            Text("api key screen")
            Button(onClick = onBack) { Text("back") }
        }
}
