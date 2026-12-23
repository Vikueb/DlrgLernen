package de.vikueb.dlrglernen.ai

import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** A text part (`{"text": …}`) of a Gemini `Content`. */
internal fun JsonArrayBuilder.addText(text: String) = addJsonObject { put("text", text) }

/** The request's `systemInstruction`: [text] as its only part. */
internal fun JsonObjectBuilder.putSystemInstruction(
    text: String,
) = putJsonObject("systemInstruction") { putJsonArray("parts") { addText(text) } }
