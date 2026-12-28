package de.vikueb.dlrglernen.data.update

import com.google.common.truth.Truth.assertThat
import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class GitHubReleasesTest {
    private val server = MockWebServer().apply { start() }
    private val releases = GitHubReleases(server.url("/"))

    @After
    fun stop() = server.shutdown()

    private fun respond(
        body: String,
        code: Int = 200,
    ) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    @Test
    fun asksForThePublishedReleasesWithoutAnyAccount() {
        respond("""[{"tag_name":"v0.3.0","draft":false,"prerelease":true}]""")

        assertThat(releases.newest()).isEqualTo(ReleaseVersion(0, 3, 0))

        val request = server.takeRequest()
        assertThat(request.method).isEqualTo("GET")
        assertThat(request.path).isEqualTo("/repos/Vikueb/DlrgLernen/releases?per_page=30")
        assertThat(request.getHeader("Accept")).isEqualTo("application/vnd.github+json")
        assertThat(request.getHeader("User-Agent")).isEqualTo("DLRG-Lernen")
        assertThat(request.getHeader("Authorization")).isNull()
        assertThat(request.getHeader("Cookie")).isNull()
    }

    @Test
    fun theNewestPublishedReleaseWinsAndOddTagsAreSkipped() {
        respond(
            """
            [{"tag_name":"v0.4.0","draft":true},
             {"tag_name":"v0.3.0","body":"<script>ignored</script>","html_url":"https://evil.example/"},
             {"tag_name":"v0.10.1-rc1"},
             {"tag_name":"latest"},
             {"tag_name":"v0.2.0","unknown":{"nested":[1,2]}}]
            """.trimIndent(),
        )

        assertThat(releases.newest()).isEqualTo(ReleaseVersion(0, 3, 0))
    }

    @Test
    fun noReleaseIsNull() {
        respond("[]")

        assertThat(releases.newest()).isNull()
    }

    @Test
    fun failuresAreIoErrors() {
        respond("""{"message":"API rate limit exceeded"}""", code = 403)
        assertThrows(IOException::class.java) { releases.newest() }

        respond("not json")
        assertThrows(IOException::class.java) { releases.newest() }

        val entry = """{"tag_name":"v0.1.0"},"""
        respond("[" + entry.repeat(GitHubReleases.MAX_BYTES / entry.length + 1) + """{"tag_name":"v0.1.0"}]""")
        assertThrows(IOException::class.java) { releases.newest() }
    }

    @Test
    fun aRedirectIsNotFollowed() {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "https://evil.example/releases"))

        assertThrows(IOException::class.java) { releases.newest() }
        assertThat(server.requestCount).isEqualTo(1)
    }
}
