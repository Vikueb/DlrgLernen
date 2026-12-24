package de.vikueb.dlrglernen.ui.importing

/** The only scheme read from a picked, shared or opened file; `file://` and others are rejected. */
internal const val CONTENT_SCHEME = "content"

/** How a PDF starts; the type of a file is recognised by content, never by its MIME type or name. */
internal val PDF_MAGIC = "%PDF-".toByteArray(Charsets.US_ASCII)

/**
 * The MIME types of the files the app opens, for the file pickers and the „Öffnen mit“/„Teilen“ intent filters of
 * `MainActivity` (`OpenAndShareManifestTest` keeps the manifest in line). They only preselect files: the readers
 * recognise the type by content.
 */
object FileTypes {
    /** Deck files; many apps report `.json` as plain text or binary, so the picker offers those too. */
    val DECK_FILE = arrayOf("application/json", "text/plain", "application/octet-stream")

    /** Documents to create cards from or to keep as an "Unterlage": PDF, plain text or Markdown. */
    val DOCUMENT = arrayOf("application/pdf", "text/plain", "text/markdown", "text/x-markdown")

    /**
     * What other apps can open or share with the app: both lists without `application/octet-stream`, which would
     * offer the app for every unknown file.
     */
    val OPENABLE: List<String> = (DECK_FILE + DOCUMENT).distinct() - "application/octet-stream"
}
