package de.vikueb.dlrglernen.domain.document

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class DocumentLimitsTest {
    private val limits = DocumentLimits(maxDocumentChars = 100, maxPages = 3, maxDocuments = 2, maxDeckChars = 150)

    @Test
    fun aDocumentWithinAllLimitsIsAccepted() {
        assertThat(limits.rejection(emptyList(), document(chars = 100, pages = 3))).isNull()
        assertThat(limits.rejection(listOf(info(chars = 50)), document(chars = 100))).isNull()
    }

    @Test
    fun aDocumentIsRejectedForEachBrokenLimit() {
        assertThat(limits.rejection(emptyList(), document(chars = 101))).isEqualTo(DocumentRejection.TOO_LONG)
        assertThat(limits.rejection(emptyList(), document(chars = 100, pages = 4))).isEqualTo(DocumentRejection.TOO_MANY_PAGES)
        assertThat(limits.rejection(listOf(info(), info()), document(chars = 10))).isEqualTo(DocumentRejection.TOO_MANY_DOCUMENTS)
        assertThat(limits.rejection(listOf(info(chars = 60)), document(chars = 91))).isEqualTo(DocumentRejection.DECK_FULL)
    }

    @Test
    fun aDocumentWithoutTextOrWithTooLittleTextPerPageIsAScan() {
        assertThat(limits.rejection(emptyList(), document(chars = 0))).isEqualTo(DocumentRejection.NO_TEXT)
        val scan = DocumentLimits().rejection(emptyList(), document(chars = 30, pages = 10))
        assertThat(scan).isEqualTo(DocumentRejection.NO_TEXT)
    }

    @Test
    fun theDefaultsAreThoseOfTheConcept() {
        val defaults = DocumentLimits()
        assertThat(defaults.maxDocumentChars).isEqualTo(1024 * 1024)
        assertThat(defaults.maxPages).isEqualTo(150)
        assertThat(defaults.maxDocuments).isEqualTo(5)
        assertThat(defaults.maxDeckChars).isEqualTo(3 * 1024 * 1024)
    }

    @Test
    fun aNewDocumentCountsItsCharactersAndKeepsAShortName() {
        val document = NewSourceDocument("x".repeat(100), SourceKind.TEXT, null, listOf(PassageDraft(0, null, null, "abc")))

        assertThat(document.charCount).isEqualTo(3)
        assertThat(document.name).hasLength(MAX_DOCUMENT_NAME_CHARS)
    }

    private fun document(
        chars: Int,
        pages: Int? = null,
    ) = NewSourceDocument(
        "Unterlage",
        if (pages == null) SourceKind.TEXT else SourceKind.PDF,
        pages,
        if (chars == 0) emptyList() else listOf(PassageDraft(0, 0, null, "a".repeat(chars))),
    )

    private fun info(chars: Int = 10) = SourceDocumentInfo(1, "Unterlage", SourceKind.TEXT, null, chars, Instant.EPOCH)
}
