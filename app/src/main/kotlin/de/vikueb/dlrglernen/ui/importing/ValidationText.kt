package de.vikueb.dlrglernen.ui.importing

import android.content.res.Resources
import androidx.annotation.StringRes
import de.vikueb.dlrglernen.R
import de.vikueb.dlrglernen.domain.model.ValidationCode

/** The German explanation of a validation problem; it follows the location ("Karte 4 · Frage" + "ist leer"). */
@get:StringRes
val ValidationCode.text: Int
    get() =
        when (this) {
            ValidationCode.NOT_JSON -> R.string.validation_not_json
            ValidationCode.TOO_LARGE -> R.string.validation_too_large
            ValidationCode.UNSUPPORTED_VERSION -> R.string.validation_unsupported_version
            ValidationCode.REQUIRED -> R.string.validation_required
            ValidationCode.WRONG_TYPE -> R.string.validation_wrong_type
            ValidationCode.BLANK -> R.string.validation_blank
            ValidationCode.TOO_LONG -> R.string.validation_too_long
            ValidationCode.INVALID_CHARACTERS -> R.string.validation_invalid_characters
            ValidationCode.INVALID_ID -> R.string.validation_invalid_id
            ValidationCode.UNKNOWN_FIELD -> R.string.validation_unknown_field
            ValidationCode.NOT_ALLOWED_FOR_TYPE -> R.string.validation_not_allowed_for_type
            ValidationCode.NOT_ONE_OF -> R.string.validation_not_one_of
            ValidationCode.TOO_MANY -> R.string.validation_too_many
            ValidationCode.TOO_FEW -> R.string.validation_too_few
            ValidationCode.INVALID_INDEX -> R.string.validation_invalid_index
            ValidationCode.DUPLICATE_INDEX -> R.string.validation_duplicate_index
            ValidationCode.DUPLICATE_ID -> R.string.validation_duplicate_id
            ValidationCode.DUPLICATE_QUESTION -> R.string.validation_duplicate_question
            ValidationCode.INVALID_LINK -> R.string.validation_invalid_link
        }

/**
 * A readable location for a reader path such as `$.cards[3].flags[0].links[1]` ("Karte 4 · Hinweis 1 · Link 2").
 * Paths it does not know are returned literally. Only the path is shown, never file content.
 */
fun describeLocation(
    path: String,
    resources: Resources,
): String {
    if (path == ROOT) return resources.getString(R.string.location_file)
    val tokens = TOKEN.findAll(path.removePrefix(ROOT)).toList()
    if (!path.startsWith(ROOT) || tokens.sumOf { it.value.length } != path.length - ROOT.length) return path
    val parts = mutableListOf<String>()
    var i = 0
    while (i < tokens.size) {
        val name = tokens[i].groupValues[1].ifEmpty { return path }
        val index =
            tokens
                .getOrNull(i + 1)
                ?.groupValues
                ?.get(2)
                ?.takeIf { it.isNotEmpty() }
        val indexed = INDEXED[name]
        parts +=
            if (index != null && indexed != null) {
                i++
                resources.getString(indexed, (index.toIntOrNull() ?: return path) + 1)
            } else {
                resources.getString(FIELDS[name] ?: return path)
            }
        i++
    }
    return parts.joinToString(SEPARATOR)
}

private const val ROOT = "$"
private const val SEPARATOR = " · "
private val TOKEN = Regex("""\.([A-Za-z]+)|\[(\d{1,9})]""")

private val INDEXED =
    mapOf(
        "cards" to R.string.location_card,
        "flags" to R.string.location_flag,
        "links" to R.string.location_link,
        "options" to R.string.location_option,
        "correct" to R.string.location_correct,
        "tags" to R.string.location_tag,
    )

private val FIELDS =
    mapOf(
        "deck" to R.string.location_deck,
        "cards" to R.string.location_cards,
        "formatVersion" to R.string.field_format_version,
        "id" to R.string.field_id,
        "title" to R.string.field_title,
        "description" to R.string.field_description,
        "version" to R.string.field_version,
        "category" to R.string.field_category,
        "type" to R.string.field_type,
        "question" to R.string.field_question,
        "answer" to R.string.field_answer,
        "options" to R.string.field_options,
        "correct" to R.string.field_correct,
        "explanation" to R.string.field_explanation,
        "provenance" to R.string.field_provenance,
        "source" to R.string.field_source,
        "tags" to R.string.field_tags,
        "flags" to R.string.field_flags,
        "severity" to R.string.field_severity,
        "note" to R.string.field_note,
        "reference" to R.string.field_reference,
        "links" to R.string.field_links,
    )
