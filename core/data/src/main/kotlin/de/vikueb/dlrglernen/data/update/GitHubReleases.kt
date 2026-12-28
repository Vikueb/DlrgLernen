package de.vikueb.dlrglernen.data.update

import de.vikueb.dlrglernen.domain.update.ReleaseVersion
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.Duration

/**
 * The project's releases on GitHub (`api.github.com`, the only host; tests point [baseUrl] at a local server): one
 * GET without account, token or cookies, no redirects, short timeouts and at most [MAX_BYTES] read. The response is
 * untrusted: only the tags are read, strictly as versions; notes, links and everything else are ignored.
 */
internal class GitHubReleases(
    private val baseUrl: HttpUrl = PRODUCTION_URL.toHttpUrl(),
    private val client: OkHttpClient = CLIENT,
) {
    /** The newest published release (pre-releases included: the app has only those so far); null if none. */
    fun newest(): ReleaseVersion? {
        val url =
            baseUrl
                .newBuilder()
                .addPathSegments("repos/Vikueb/DlrgLernen/releases")
                .addQueryParameter("per_page", "30")
                .build()
        val request =
            Request
                .Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "DLRG-Lernen")
                .build()
        val body =
            client.newCall(request).execute().use { response ->
                if (response.code != 200) throw IOException("GitHub answered ${response.code}")
                val source = response.body?.source() ?: throw IOException("no body")
                // Buffers at most MAX_BYTES + 1: true means there is more than the limit.
                if (source.request(MAX_BYTES + 1L)) throw IOException("release list too large")
                source.buffer.readUtf8()
            }
        val releases =
            try {
                JSON.decodeFromString<List<Release>>(body)
            } catch (e: SerializationException) {
                throw IOException("unreadable release list", e)
            } catch (e: IllegalArgumentException) {
                throw IOException("unreadable release list", e)
            }
        return releases.filterNot { it.draft }.mapNotNull { ReleaseVersion.parse(it.tag) }.maxOrNull()
    }

    @Serializable
    private data class Release(
        @SerialName("tag_name") val tag: String,
        val draft: Boolean = false,
    )

    companion object {
        const val PRODUCTION_URL = "https://api.github.com"

        /** 30 releases with their notes stay far below; more is not a release list. */
        const val MAX_BYTES = 512 * 1024

        private val JSON = Json { ignoreUnknownKeys = true }

        private val CLIENT: OkHttpClient by lazy {
            OkHttpClient
                .Builder()
                .connectTimeout(Duration.ofSeconds(10))
                .readTimeout(Duration.ofSeconds(10))
                .callTimeout(Duration.ofSeconds(20))
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .build()
        }
    }
}
