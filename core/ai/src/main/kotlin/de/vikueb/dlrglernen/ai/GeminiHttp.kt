package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.security.ApiKey
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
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

    /**
     * Starts a resumable upload of a PDF of [size] bytes named [displayName] (`POST /upload/v1beta/files`); the
     * upload URL comes back in the `x-goog-upload-url` header (check it with [uploadUrl]).
     */
    fun startUpload(
        key: ApiKey,
        size: Long,
        displayName: String,
    ): Call =
        call(
            key,
            Request
                .Builder()
                .url(uploadPath)
                .header("X-Goog-Upload-Protocol", "resumable")
                .header("X-Goog-Upload-Command", "start")
                .header("X-Goog-Upload-Header-Content-Length", size.toString())
                .header("X-Goog-Upload-Header-Content-Type", PDF.toString())
                .post(buildJsonObject { putJsonObject("file") { put("display_name", displayName) } }.toString().toRequestBody(JSON)),
        )

    /**
     * The upload URL of a [startUpload] answer, only if it is an upload session of the API itself: scheme, host and
     * port of [baseUrl] (`https://generativelanguage.googleapis.com` in production), the path `/upload/v1beta/files`
     * and an `upload_id`. Anything else is refused, so the document never goes elsewhere.
     */
    fun uploadUrl(header: String?): HttpUrl? =
        header?.toHttpUrlOrNull()?.takeIf {
            it.scheme == baseUrl.scheme &&
                it.host == baseUrl.host &&
                it.port == baseUrl.port &&
                it.encodedPath == uploadPath.encodedPath &&
                !it.queryParameter("upload_id").isNullOrEmpty()
        }

    /** Where uploads start, and the only path an upload session may continue at. */
    private val uploadPath: HttpUrl = baseUrl.newBuilder().addPathSegments("upload/v1beta/files").build()

    /**
     * Sends [file] to [uploadUrl] and finalizes the upload; the answer holds the new `file`. Without the key, as in
     * Google's example: the upload URL itself identifies the session.
     */
    fun upload(
        uploadUrl: HttpUrl,
        file: File,
    ): Call =
        client.newCall(
            Request
                .Builder()
                .url(uploadUrl)
                .header("X-Goog-Upload-Offset", "0")
                .header("X-Goog-Upload-Command", "upload, finalize")
                .post(file.asRequestBody(PDF))
                .build(),
        )

    /** `GET /v1beta/{name}`: the file's metadata (e.g. its processing state). */
    fun getFile(
        key: ApiKey,
        name: String,
    ): Call = call(key, Request.Builder().url(fileUrl(name)))

    /** `DELETE /v1beta/{name}`. */
    fun deleteFile(
        key: ApiKey,
        name: String,
    ): Call = call(key, Request.Builder().url(fileUrl(name)).delete())

    private fun fileUrl(name: String): HttpUrl {
        require(isFileName(name)) { "not a file name" }
        return baseUrl
            .newBuilder()
            .addPathSegment("v1beta")
            .addPathSegments(name)
            .build()
    }

    private fun call(
        key: ApiKey,
        request: Request.Builder,
    ): Call = client.newCall(request.header(API_KEY_HEADER, key.value).build())

    companion object {
        const val PRODUCTION_URL = "https://generativelanguage.googleapis.com"
        private const val API_KEY_HEADER = "x-goog-api-key"
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private val PDF = "application/pdf".toMediaType()

        /** A file's resource name: "files/" and up to 40 lowercase letters, digits or dashes (Files API reference). */
        private val FILE_NAME = Regex("files/[a-z0-9-]{1,40}")

        fun isFileName(name: String): Boolean = FILE_NAME.matches(name)

        /** The URI a request refers to file [name] by; built here, never taken from an answer. */
        fun fileUri(name: String): String {
            require(isFileName(name)) { "not a file name" }
            return "$PRODUCTION_URL/v1beta/$name"
        }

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

        /**
         * For the card generation: uploads of up to 32 MiB on mobile data, and answers of up to 32 000 tokens that
         * take minutes (like the Anthropic generation client).
         */
        fun forGeneration() =
            GeminiHttp(
                client =
                    chatClient
                        .newBuilder()
                        .writeTimeout(Duration.ofSeconds(60))
                        .readTimeout(Duration.ofSeconds(120))
                        .callTimeout(Duration.ofMinutes(20))
                        .build(),
            )
    }
}
