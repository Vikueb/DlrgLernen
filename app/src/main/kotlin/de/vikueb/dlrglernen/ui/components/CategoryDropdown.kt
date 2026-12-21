package de.vikueb.dlrglernen.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.DeckCategory
import de.vikueb.dlrglernen.ui.format.label

/** Chooses one of the fixed deck categories ("Bereich"). */
@Composable
fun CategoryDropdown(
    category: DeckCategory,
    onSelect: (DeckCategory) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) = ValueDropdown(
    stringResource(R.string.field_category),
    category,
    DeckCategory.entries,
    { stringResource(it.label) },
    onSelect,
    modifier,
    enabled,
)

/** A read-only text field that opens a menu of [options]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ValueDropdown(
    label: String,
    selected: T,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded && enabled, onExpandedChange = { expanded = it && enabled }, modifier = modifier) {
        OutlinedTextField(
            value = optionLabel(selected),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
        )
        // The scope's ExposedDropdownMenu is not resolvable with this Material 3 version; a sized DropdownMenu does the same.
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }, modifier = Modifier.exposedDropdownSize()) {
            options.forEach {
                DropdownMenuItem(
                    text = { Text(optionLabel(it)) },
                    onClick = {
                        expanded = false
                        onSelect(it)
                    },
                )
            }
        }
    }
}
