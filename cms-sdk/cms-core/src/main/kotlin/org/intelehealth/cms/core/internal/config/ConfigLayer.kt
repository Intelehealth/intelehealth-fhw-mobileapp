package org.intelehealth.cms.core.internal.config

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The five config layers, in the order they are applied. */
internal enum class Layer {
    SDK_DEFAULT,
    PACK,
    BUNDLED,
    REMOTE,
    HOST,
}

/** One layer's values, flattened to dotted keys ("evidence.minClipSeconds"). */
internal class ConfigLayer(
    val layer: Layer,
    val values: Map<String, JsonElement>,
)

/** Flattens nested JSON objects into dotted keys; arrays and primitives are leaves. */
internal fun JsonObject.flatten(prefix: String = ""): Map<String, JsonElement> =
    buildMap {
        this@flatten.forEach { (name, value) ->
            val key = if (prefix.isEmpty()) name else "$prefix.$name"
            if (value is JsonObject) putAll(value.flatten(key)) else put(key, value)
        }
    }
