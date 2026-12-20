package de.vikueb.dlrglernen.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import de.vikueb.dlrglernen.ui.theme.DlrgTheme
import de.vikueb.dlrglernen.ui.theme.Spacing

/** Light and dark preview of a component; excluded from coverage like `@Preview`. */
@Retention(AnnotationRetention.BINARY)
@Preview(name = "Hell", showBackground = true)
@Preview(name = "Dunkel", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL)
annotation class LightDarkPreviews

/** The app theme on a surface with padding, for previews. */
@Composable
fun PreviewTheme(content: @Composable () -> Unit) =
    DlrgTheme {
        Surface { Column(Modifier.padding(Spacing.l)) { content() } }
    }
