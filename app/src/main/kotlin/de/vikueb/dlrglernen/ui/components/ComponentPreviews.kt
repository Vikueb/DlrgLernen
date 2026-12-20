package de.vikueb.dlrglernen.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.ContentFlag
import de.vikueb.dlrglernen.domain.model.ContentFlag.Severity
import de.vikueb.dlrglernen.domain.model.Provenance
import de.vikueb.dlrglernen.domain.model.Rating
import de.vikueb.dlrglernen.domain.model.SourceLink
import de.vikueb.dlrglernen.ui.format.Interval

@LightDarkPreviews
@Composable
private fun FlipCardQuestionPreview() =
    PreviewTheme {
        FlipCard("Was ist bei einer Atemspende zu beachten?", "Kopf überstrecken.", false, {})
    }

@LightDarkPreviews
@Composable
private fun FlipCardAnswerPreview() =
    PreviewTheme { FlipCard("Was ist bei einer Atemspende zu beachten?", "Kopf überstrecken, Nase verschließen.", true, {}) }

@LightDarkPreviews
@Composable
private fun RatingBarPreview() =
    PreviewTheme {
        RatingBar(
            mapOf(
                Rating.AGAIN to Interval.LessThanMinute,
                Rating.HARD to Interval.Minutes(10),
                Rating.GOOD to Interval.Days(3),
                Rating.EASY to Interval.Months(2),
            ),
            enabled = true,
            onRate = {},
        )
    }

@LightDarkPreviews
@Composable
private fun ContentFlagBannersPreview() =
    PreviewTheme {
        ContentFlagBanners(
            listOf(
                ContentFlag(Severity.INFO, "Formulierung vereinfacht.", Provenance.AUTHOR),
                ContentFlag(
                    Severity.WARNING,
                    "Leitlinie 2025 empfiehlt 100–120/min.",
                    Provenance.AI,
                    "ERC 2025",
                    listOf(SourceLink("https://doi.org/10.1016/j.resuscitation.2025.110771")),
                ),
            ),
        )
    }

@LightDarkPreviews
@Composable
private fun BannerPreview() =
    PreviewTheme {
        Banner(R.drawable.ic_warning, MaterialTheme.colorScheme.errorContainer, title = "Titel") { Text("Inhalt des Hinweises") }
    }

@LightDarkPreviews
@Composable
private fun SmallNotesPreview() =
    PreviewTheme {
        SourceReference("Teilnehmerunterlage S. 12")
        Disclaimer()
        CardLabel(R.string.study_question)
    }

@LightDarkPreviews
@Composable
private fun ProgressBarPreview() = PreviewTheme { ProgressBar(0.4f) }

@LightDarkPreviews
@Composable
private fun LoadingStatePreview() = PreviewTheme { LoadingState("Wird geladen …") }

@LightDarkPreviews
@Composable
private fun EmptyStatePreview() = PreviewTheme { EmptyState("Keine Karten", "Dieses Deck ist leer.", action = StateAction("Aktion") {}) }

@LightDarkPreviews
@Composable
private fun ErrorStatePreview() = PreviewTheme { ErrorState("Fehler", body = "Etwas ging schief.", action = StateAction("Zurück") {}) }

@LightDarkPreviews
@Composable
private fun BackTopAppBarPreview() = PreviewTheme { BackTopAppBar("Karten", {}, subtitle = "San A") }

@LightDarkPreviews
@Composable
private fun TopLevelScaffoldPreview() = PreviewTheme { TopLevelScaffold("Statistik") { Text("Inhalt", Modifier.padding(it)) } }
