package de.vikueb.dlrglernen.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class SourceLinkTest {
    @Test
    fun acceptsAbsoluteHttpsUrlsAndExposesTheLowercaseHost() {
        val link = SourceLink("https://doi.org/10.1016/s0196-0644(89)80515-3")
        assertThat(link.url).isEqualTo("https://doi.org/10.1016/s0196-0644(89)80515-3")
        assertThat(link.host).isEqualTo("doi.org")
        assertThat(SourceLink("https://WWW.ERC.edu:443/a?b=c#d").host).isEqualTo("www.erc.edu")
    }

    @Test
    fun acceptsUrlsUpToTheMaximumLength() {
        val prefix = "https://example.org/"
        val url = prefix + "a".repeat(SourceLink.MAX_LENGTH - prefix.length)
        assertThat(SourceLink.violation(url)).isNull()
        assertThat(
            SourceLink.violation(url + "a"),
        ).isEqualTo(Violation(ValidationCode.TOO_LONG, "must be at most ${SourceLink.MAX_LENGTH} characters"))
    }

    @Test
    fun rejectsEverythingButHttpsWithAHost() {
        listOf(
            "http://doi.org/x",
            "javascript:alert(1)",
            "intent://scan/#Intent;scheme=zxing;end",
            "file:///etc/passwd",
            "HTTPS://doi.org/x",
            "https:doi.org/x",
            "https:///path",
            "https://",
            "//doi.org/x",
            "doi.org/x",
            "",
        ).forEach {
            assertThat(
                SourceLink.violation(it),
            ).isEqualTo(Violation(ValidationCode.INVALID_LINK, "must be an absolute https URL with a host"))
        }
    }

    @Test
    fun rejectsUserinfoWhitespaceControlBidiAndNonAsciiCharacters() {
        assertThat(
            SourceLink.violation("https://user:pw@evil.example/"),
        ).isEqualTo(Violation(ValidationCode.INVALID_LINK, "must not contain user information"))
        assertThat(
            SourceLink.violation("https://doi.org@evil.example/"),
        ).isEqualTo(Violation(ValidationCode.INVALID_LINK, "must not contain user information"))
        listOf(
            "https://doi.org/a b",
            " https://doi.org/",
            "https://doi.org/\n",
            "https://doi.org/\u0000",
            "https://doi.org/\u202Egro.live",
            "https://dоi.org/",
            "https://doi.org/\u00A0",
        ).forEach {
            assertThat(
                SourceLink.violation(it),
            ).isEqualTo(Violation(ValidationCode.INVALID_LINK, "must only contain printable ASCII characters (no spaces)"))
        }
    }

    @Test
    fun rejectsMalformedUrls() {
        assertThat(
            SourceLink.violation("https://doi.org/%zz"),
        ).isEqualTo(Violation(ValidationCode.INVALID_LINK, "must be an absolute https URL with a host"))
        assertThat(
            SourceLink.violation("https://doi.org/<script>"),
        ).isEqualTo(Violation(ValidationCode.INVALID_LINK, "must be an absolute https URL with a host"))
    }

    @Test
    fun constructorRequiresAValidUrl() {
        assertThrows(IllegalArgumentException::class.java) { SourceLink("http://doi.org/x") }
    }
}
