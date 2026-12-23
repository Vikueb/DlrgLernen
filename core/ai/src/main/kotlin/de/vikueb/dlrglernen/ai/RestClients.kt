package de.vikueb.dlrglernen.ai

import okhttp3.OkHttpClient
import java.time.Duration

/**
 * The OkHttp clients of the REST providers (Gemini, OpenAI), shared so both behave alike: redirects are never
 * followed (they would carry the key header and the content to another host), no logging interceptor (bodies hold
 * learning content and questions), no retries of failed answers (the UI offers its own); only OkHttp's own recovery
 * from a stale pooled connection stays on.
 */
internal object RestClients {
    /** Reads may pause while the model thinks; a whole answer may take a few minutes (like the Anthropic chat). */
    val chat: OkHttpClient by lazy {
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
    val verification: OkHttpClient by lazy { chat.newBuilder().callTimeout(Duration.ofSeconds(20)).build() }

    /**
     * For the card generation: uploads of up to 32 MiB on mobile data, and answers of up to 32 000 tokens that take
     * minutes (like the Anthropic generation client).
     */
    val generation: OkHttpClient by lazy {
        chat
            .newBuilder()
            .writeTimeout(Duration.ofSeconds(60))
            .readTimeout(Duration.ofSeconds(120))
            .callTimeout(Duration.ofMinutes(20))
            .build()
    }
}
