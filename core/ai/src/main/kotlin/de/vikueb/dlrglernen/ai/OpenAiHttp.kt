package de.vikueb.dlrglernen.ai

import de.vikueb.dlrglernen.security.ApiKey
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.time.Duration

/**
 * Calls of the OpenAI API (`api.openai.com`) over plain OkHttp. The key goes only into the `Authorization: Bearer`
 * header, never into a URL, and is passed per call, so a replaced or deleted key takes effect at once. Only HTTPS is
 * used in production ([PRODUCTION_URL]); tests point [baseUrl] at a local server. The clients ([RestClients]) follow
 * no redirects, log nothing and retry nothing. No organization or project header: a project key belongs to one
 * project.
 */
internal class OpenAiHttp(
    private val baseUrl: HttpUrl = PRODUCTION_URL.toHttpUrl(),
    private val client: OkHttpClient = RestClients.chat,
) {
    /** `POST /v1/responses` with the JSON [body] (a streamed response). */
    fun createResponse(
        key: ApiKey,
        body: String,
    ): Call = call(key, Request.Builder().url(v1("responses")).post(body.toRequestBody(JSON)))

    /** `GET /v1/models`: authenticated, but free of tokens. */
    fun listModels(key: ApiKey): Call = call(key, Request.Builder().url(v1("models")))

    /**
     * `POST /v1/files` (multipart): [file] as model input (`user_data`), deleted by OpenAI [expiry] after its upload
     * unless the app deletes it first. The file's own (random) name is sent, never the user's file name.
     */
    fun uploadFile(
        key: ApiKey,
        file: File,
        expiry: Duration,
    ): Call =
        call(
            key,
            Request.Builder().url(v1("files")).post(
                MultipartBody
                    .Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("purpose", "user_data")
                    .addFormDataPart("expires_after[anchor]", "created_at")
                    .addFormDataPart("expires_after[seconds]", expiry.seconds.toString())
                    .addFormDataPart("file", file.name, file.asRequestBody(PDF))
                    .build(),
            ),
        )

    /** `DELETE /v1/files/{id}`. */
    fun deleteFile(
        key: ApiKey,
        id: String,
    ): Call {
        require(isFileId(id)) { "not a file id" }
        return call(key, Request.Builder().url(v1("files").newBuilder().addPathSegment(id).build()).delete())
    }

    private fun v1(path: String): HttpUrl =
        baseUrl
            .newBuilder()
            .addPathSegment("v1")
            .addPathSegment(path)
            .build()

    private fun call(
        key: ApiKey,
        request: Request.Builder,
    ): Call = client.newCall(request.header("Authorization", "Bearer ${key.value}").build())

    companion object {
        const val PRODUCTION_URL = "https://api.openai.com"
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private val PDF = "application/pdf".toMediaType()

        /** A file id as OpenAI returns it ("file-abc123"); anything else never goes into a URL or a request. */
        private val FILE_ID = Regex("file-[A-Za-z0-9_-]{1,64}")

        fun isFileId(id: String): Boolean = FILE_ID.matches(id)

        /** For the key check in the settings. */
        fun forVerification() = OpenAiHttp(client = RestClients.verification)

        /** For the card generation: large uploads and long answers. */
        fun forGeneration() = OpenAiHttp(client = RestClients.generation)
    }
}
