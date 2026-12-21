package de.vikueb.dlrglernen.domain.model

import java.net.URI
import java.net.URISyntaxException

/**
 * A web link to a source backing a [ContentFlag]. Links come from untrusted files and AI output, so only plain
 * absolute `https://` URLs with a host are accepted: printable ASCII only (no spaces, control, bidi or look-alike
 * characters; international hosts must be given in punycode) and no user information (`https://doi.org@evil/`).
 */
data class SourceLink(
    val url: String,
) {
    /** Lowercase host name, shown next to the link so the reader sees where it leads. */
    val host: String

    init {
        violation(url)?.let { throw IllegalArgumentException("link ${it.message}") }
        host = checkNotNull(URI(url).host).lowercase()
    }

    companion object {
        const val MAX_LENGTH = 500
        private const val PREFIX = "https://"

        /** Why [url] is not an acceptable link, or null if it is. */
        fun violation(url: String): Violation? {
            val uri = if (url.startsWith(PREFIX)) parse(url) else null
            return when {
                url.length > MAX_LENGTH -> Violation(ValidationCode.TOO_LONG, "must be at most $MAX_LENGTH characters")
                url.any { it !in '!'..'~' } -> invalid("must only contain printable ASCII characters (no spaces)")
                uri?.host.isNullOrEmpty() -> invalid("must be an absolute https URL with a host")
                uri.rawUserInfo != null -> invalid("must not contain user information")
                else -> null
            }
        }

        private fun invalid(message: String) = Violation(ValidationCode.INVALID_LINK, message)

        private fun parse(url: String): URI? =
            try {
                URI(url)
            } catch (_: URISyntaxException) {
                null
            }
    }
}
