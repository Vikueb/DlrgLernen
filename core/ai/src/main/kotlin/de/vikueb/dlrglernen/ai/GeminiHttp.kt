package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.security.ApiKey
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Duration

/**
 * Calls of the Gemini API (`generativelanguage.googleapis.com`) over plain OkHttp. The key goes only into the
 * `x-goog-api-key` header, never into a URL (URLs end up in logs and proxies), and is passed per call, so a replaced
 * or deleted key takes effect at once. There is no logging interceptor: bodies contain learning content and
 * questions. Only HTTPS is used in production ([PRODUCTION_URL]; the app's network security config forbids
 * cleartext); tests point [baseUrl] at a local server. Redirects are never followed: they would carry the key header
 * and the content to another host. No retries of failed answers (the chat offers its own); only OkHttp's own recovery
 * from a stale pooled connection stays on.
 */
internal class GeminiHttp(
    private val baseUrl: HttpUrl = PRODUCTION_URL.toHttpUrl(),
    private val client: OkHttpClient = chatClient,
) {
    /** `POST /v1beta/models/{model}:streamGenerateContent?alt=sse` with the JSON [body]. */
    fun streamGenerateContent(
        key: ApiKey,
        model: String,
        body: String,
    ): Call =
        call(
            key,
            Request
                .Builder()
                .url(
                    baseUrl
                        .newBuilder()
                        .addPathSegments("v1beta/models")
                        .addPathSegment("$model:streamGenerateContent")
                        .addQueryParameter("alt", "sse")
                        .build(),
                ).post(body.toRequestBody(JSON)),
        )

    /** `GET /v1beta/models?pageSize=1`: authenticated, but free of tokens. */
    fun listOneModel(key: ApiKey): Call =
        call(
            key,
            Request.Builder().url(
                baseUrl
                    .newBuilder()
                    .addPathSegments("v1beta/models")
                    .addQueryParameter("pageSize", "1")
                    .build(),
            ),
        )

    private fun call(
        key: ApiKey,
        request: Request.Builder,
    ): Call = client.newCall(request.header(API_KEY_HEADER, key.value).build())

    companion object {
        const val PRODUCTION_URL = "https://generativelanguage.googleapis.com"
        private const val API_KEY_HEADER = "x-goog-api-key"
        private val JSON = "application/json; charset=utf-8".toMediaType()

        /** Reads may pause while the model thinks; a whole answer may take a few minutes (like the Anthropic chat). */
        private val chatClient: OkHttpClient by lazy {
            OkHttpClient
                .Builder()
                .connectTimeout(Duration.ofSeconds(15))
                .writeTimeout(Duration.ofSeconds(30))
                .readTimeout(Duration.ofSeconds(60))
                .callTimeout(Duration.ofMinutes(5))
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }

        /** For the key check in the settings: the user waits for it, so it fails fast. */
        fun forVerification() = GeminiHttp(client = chatClient.newBuilder().callTimeout(Duration.ofSeconds(20)).build())
    }
}
