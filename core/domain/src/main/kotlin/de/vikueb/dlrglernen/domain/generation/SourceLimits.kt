package de.vikueb.dlrglernen.domain.generation

/**
 * Limits for documents cards are generated from (docs/design/phase5-import-ui.md §1). 150 pages at up to ~4 500
 * tokens each fit into a 1 M context with room for the prompt and the output; 32 MiB bounds upload time and mobile
 * data. Text: 1 MiB is ~300 000 tokens.
 */
data class SourceLimits(
    val maxPdfBytes: Int = 32 * MIB,
    val maxPdfPages: Int = 150,
    val maxTextBytes: Int = MIB,
) {
    companion object {
        private const val MIB = 1024 * 1024
    }
}
