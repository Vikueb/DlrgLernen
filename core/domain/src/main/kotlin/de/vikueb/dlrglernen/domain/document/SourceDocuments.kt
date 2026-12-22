package de.vikueb.dlrglernen.domain.document

import java.time.Instant

/** What a source document was read from. */
enum class SourceKind { PDF, TEXT }

/** Characters of a document's display name. */
const val MAX_DOCUMENT_NAME_CHARS = 80

/** Characters of one passage: a few paragraphs, so several fit into one question. */
const val MAX_PASSAGE_CHARS = 1_200

/**
 * One page of a document's text: [index] is the 0-based page of a PDF (null for plain text), [label] its printed
 * page number if one was recognised.
 */
data class SourcePage(
    val index: Int?,
    val label: String?,
    val text: String,
)

/** A passage before it is stored: its [ordinal] in the document and the page it is on. */
data class PassageDraft(
    val ordinal: Int,
    val pageIndex: Int?,
    val pageLabel: String?,
    val text: String,
)

/** A stored passage of a deck's source document. Its text is untrusted (it comes from a user's file). */
data class SourcePassage(
    val id: Long,
    val documentId: Long,
    val documentName: String,
    val ordinal: Int,
    val pageIndex: Int?,
    val pageLabel: String?,
    val text: String,
) {
    /** Where the passage is: "S. 32" (printed page), "PDF-S. 5" (page of the file) or "Abschnitt 3" (plain text). */
    val citation: String
        get() =
            when {
                pageLabel != null -> "S. $pageLabel"
                pageIndex != null -> "PDF-S. ${pageIndex + 1}"
                else -> "Abschnitt ${ordinal + 1}"
            }
}

/** Characters of the excerpt a [PassageRef] keeps. */
const val MAX_EXCERPT_CHARS = 160

/**
 * A passage an answer was given with, stored with the answer and shown as "Verwendete Stellen": where it is and how
 * it starts, so it can still be shown after its document was removed.
 */
data class PassageRef(
    val passageId: Long,
    val citation: String,
    val documentName: String = "",
    val excerpt: String = "",
) {
    companion object {
        fun of(passage: SourcePassage): PassageRef {
            val flat = passage.text.replace(WHITESPACE, " ").trim()
            val excerpt = if (flat.length <= MAX_EXCERPT_CHARS) flat else shorten(flat)
            return PassageRef(passage.id, passage.citation, passage.documentName, excerpt)
        }

        /** Cut before [MAX_EXCERPT_CHARS] at a word end, marked with " …". */
        private fun shorten(text: String): String {
            val cut = text.take(MAX_EXCERPT_CHARS - 2)
            val word = if (text[cut.length] == ' ' || ' ' !in cut) cut else cut.substringBeforeLast(' ')
            return word.trimEnd() + " …"
        }

        private val WHITESPACE = Regex("\\s+")
    }
}

/** A stored document, without its text. */
data class SourceDocumentInfo(
    val id: Long,
    val name: String,
    val kind: SourceKind,
    val pageCount: Int?,
    val charCount: Int,
    val createdAt: Instant,
)

/** A document to store with its [passages]; the [name] is cut to [MAX_DOCUMENT_NAME_CHARS]. */
class NewSourceDocument(
    name: String,
    val kind: SourceKind,
    val pageCount: Int?,
    val passages: List<PassageDraft>,
) {
    val name: String = name.take(MAX_DOCUMENT_NAME_CHARS)
    val charCount: Int = passages.sumOf { it.text.length }

    /** Whether [stored] is this document added before (same name and length): it is then replaced, not doubled. */
    fun sameAs(stored: SourceDocumentInfo): Boolean = name == stored.name && charCount == stored.charCount
}

/** Why a document cannot be stored. */
enum class DocumentRejection {
    /** No text, or so little per page that it is a scan. */
    NO_TEXT,
    TOO_LONG,
    TOO_MANY_PAGES,
    TOO_MANY_DOCUMENTS,

    /** The deck's documents together would be too large. */
    DECK_FULL,
}

/** Limits of the stored documents (docs/design/phase8-document-search.md §2); nothing is cut silently. */
data class DocumentLimits(
    val maxDocumentChars: Int = MIB,
    val maxPages: Int = 150,
    val maxDocuments: Int = 5,
    val maxDeckChars: Int = 3 * MIB,
    val minCharsPerPage: Int = 20,
) {
    /** Why [document] cannot join the deck's [existing] documents, or null if it can. */
    fun rejection(
        existing: List<SourceDocumentInfo>,
        document: NewSourceDocument,
    ): DocumentRejection? =
        when {
            document.charCount == 0 || document.charCount < (document.pageCount ?: 0) * minCharsPerPage -> DocumentRejection.NO_TEXT
            document.charCount > maxDocumentChars -> DocumentRejection.TOO_LONG
            (document.pageCount ?: 0) > maxPages -> DocumentRejection.TOO_MANY_PAGES
            existing.size >= maxDocuments -> DocumentRejection.TOO_MANY_DOCUMENTS
            existing.sumOf { it.charCount.toLong() } + document.charCount > maxDeckChars -> DocumentRejection.DECK_FULL
            else -> null
        }

    private companion object {
        const val MIB = 1024 * 1024
    }
}
