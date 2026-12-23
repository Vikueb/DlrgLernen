package de.vikueb.dlrglernen.ai

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.LogLevel
import com.anthropic.core.RequestOptions
import com.anthropic.core.Timeout
import com.anthropic.core.http.HttpClient
import com.anthropic.core.http.HttpRequest
import com.anthropic.core.http.HttpResponse
import com.anthropic.core.http.Interceptor
import de.vikueb.dlrglernen.security.ApiKey
import java.time.Duration
import java.util.concurrent.CompletableFuture

/**
 * Creates an Anthropic client per request, so the key is read fresh from the secret store each time (a replaced or
 * deleted key takes effect immediately, without cache invalidation) and no client holds it longer than one request.
 * Chat questions are rare enough that the extra connection set-up does not matter. The SDK's own logging and telemetry are off: request and response bodies contain
 * learning content and questions. Only HTTPS is used in production ([PRODUCTION_URL]; the app's network security
 * config forbids cleartext); tests point [baseUrl] at a local server. Redirects are never followed ([NoRedirects]):
 * they would carry the key and the content to another host.
 */
internal class AnthropicClients(
    private val baseUrl: String = PRODUCTION_URL,
    private val maxRetries: Int = MAX_RETRIES,
    private val timeout: Timeout = TIMEOUT,
) {
    fun create(key: ApiKey): AnthropicClient =
        AnthropicOkHttpClient
            .builder()
            .apiKey(key.value)
            .baseUrl(baseUrl)
            .maxRetries(maxRetries)
            .timeout(timeout)
            .logLevel(LogLevel.OFF)
            .openTelemetry(false)
            .addInterceptor(NoRedirects)
            .build()

    companion object {
        const val PRODUCTION_URL = "https://api.anthropic.com"

        /** One retry (honouring `retry-after`) for 429/5xx/connection errors; more would keep the user waiting. */
        const val MAX_RETRIES = 1

        /** For the key check in the settings: the user waits for it, so it fails fast and is not retried. */
        fun forVerification() = AnthropicClients(maxRetries = 0, timeout = Timeout.builder().request(Duration.ofSeconds(20)).build())

        /**
         * For the card generation: an upload of up to 32 MiB on a mobile connection, and answers of up to 32 000 tokens
         * (thinking included) that may take many minutes. Its requests are not retried by the SDK: the generation
         * retries each one itself, counted and shown ([TransientRetry]).
         */
        fun forGeneration() =
            AnthropicClients(
                maxRetries = 0,
                timeout =
                    Timeout
                        .builder()
                        .connect(Duration.ofSeconds(15))
                        .write(Duration.ofSeconds(60))
                        .read(Duration.ofSeconds(120))
                        .request(Duration.ofMinutes(20))
                        .build(),
            )

        /** Reads may pause while the model thinks (the API sends pings); a whole answer may take a few minutes. */
        private val TIMEOUT: Timeout =
            Timeout
                .builder()
                .connect(Duration.ofSeconds(15))
                .write(Duration.ofSeconds(30))
                .read(Duration.ofSeconds(60))
                .request(Duration.ofMinutes(5))
                .build()
    }
}

/**
 * The SDK's OkHttp client follows redirects unless a request says otherwise, and has no client-wide switch; this
 * interceptor says so for every request. All other options of the request are kept.
 */
private object NoRedirects : Interceptor {
    private val NO_REDIRECTS = RequestOptions.builder().followRedirects(false).build()

    override fun intercept(httpClient: HttpClient): HttpClient =
        object : HttpClient by httpClient {
            override fun execute(
                request: HttpRequest,
                requestOptions: RequestOptions,
            ): HttpResponse = httpClient.execute(request, NO_REDIRECTS.applyDefaults(requestOptions))

            override fun executeAsync(
                request: HttpRequest,
                requestOptions: RequestOptions,
            ): CompletableFuture<HttpResponse> = httpClient.executeAsync(request, NO_REDIRECTS.applyDefaults(requestOptions))
        }
}
