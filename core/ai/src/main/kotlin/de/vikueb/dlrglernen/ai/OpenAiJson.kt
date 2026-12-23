package de.vikueb.dlrglernen.ai

import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** An `input_text` part; [breakpoint] ends a prefix worth caching (`prompt_cache_breakpoint`). */
internal fun JsonArrayBuilder.addInputText(
    text: String,
    breakpoint: Boolean = false,
) = addJsonObject {
    put("type", "input_text")
    put("text", text)
    if (breakpoint) putCacheBreakpoint()
}

/** Only breakpoints write the cache (`prompt_cache_options.mode` `explicit`), no automatic writes at 1.25× input. */
internal fun JsonObjectBuilder.putExplicitCaching() = putJsonObject("prompt_cache_options") { put("mode", "explicit") }

/** An explicit cache breakpoint after this content part. */
internal fun JsonObjectBuilder.putCacheBreakpoint() = putJsonObject("prompt_cache_breakpoint") { put("mode", "explicit") }

/**
 * The system prompt as the first `developer` message of `input`. Not `instructions`: from GPT-6.2 on, those go after
 * the input, outside every cached prefix, and are billed uncached on every request (docs/guides/prompt-caching).
 */
internal fun JsonArrayBuilder.addDeveloperMessage(text: String) =
    addJsonObject {
        put("role", "developer")
        putJsonArray("content") { addInputText(text) }
    }

/**
 * What every request of the app sends: no stored response (the default would keep it for at least 30 days), the
 * answer as a stream, [maxOutputTokens] for text and reasoning together, and the reasoning [effort].
 */
internal fun JsonObjectBuilder.putResponseSettings(
    maxOutputTokens: Long,
    effort: String,
) {
    put("max_output_tokens", maxOutputTokens)
    putJsonObject("reasoning") { put("effort", effort) }
    put("store", false)
    put("stream", true)
}
