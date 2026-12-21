package io.github.leonardroepcke.fallow.core

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private const val PIN_SALT = "io.github.leonardroepcke.fallow.pin"
private const val PIN_ROUNDS = 60_000
private const val PIN_BITS = 256

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

fun encodeConfig(config: Config): String = json.encodeToString(Config.serializer(), config)

fun decodeConfig(text: String): Config? = decodeOrNull(Config.serializer(), text)

fun encodeRuntime(runtime: RuntimeState): String = json.encodeToString(RuntimeState.serializer(), runtime)

fun decodeRuntime(text: String): RuntimeState? = decodeOrNull(RuntimeState.serializer(), text)

fun hashPin(pin: String): String {
    val spec = PBEKeySpec(pin.toCharArray(), PIN_SALT.toByteArray(), PIN_ROUNDS, PIN_BITS)
    val hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    return hash.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
}

fun rebaseConfig(base: Config, current: Config, pending: Config): Config {
    val serializer = Config.serializer()
    val merged = mergeElements(
        json.encodeToJsonElement(serializer, base),
        json.encodeToJsonElement(serializer, current),
        json.encodeToJsonElement(serializer, pending),
    )
    return merged?.let { json.decodeFromJsonElement(serializer, it) } ?: current
}

private fun <Value> decodeOrNull(serializer: KSerializer<Value>, text: String): Value? = try {
    json.decodeFromString(serializer, text)
} catch (_: IllegalArgumentException) {
    null
}

private fun mergeElements(base: JsonElement?, current: JsonElement?, pending: JsonElement?): JsonElement? = when {
    current == base -> pending
    pending == base || pending == current -> current
    listOf(base, current, pending).all(::isPlainObject) ->
        mergeMaps(base as JsonObject, current as JsonObject, pending as JsonObject).let(::JsonObject)
    listOf(base, current, pending).all(::isIdentifiedArray) ->
        JsonArray(mergeMaps(byId(base), byId(current), byId(pending)).values.toList())
    else -> current
}

private fun mergeMaps(
    base: Map<String, JsonElement>,
    current: Map<String, JsonElement>,
    pending: Map<String, JsonElement>,
): Map<String, JsonElement> = (current.keys + pending.keys)
    .mapNotNull { key -> mergeElements(base[key], current[key], pending[key])?.let { key to it } }
    .toMap()

private fun isPlainObject(element: JsonElement?): Boolean = element is JsonObject && "type" !in element

private fun isIdentifiedArray(element: JsonElement?): Boolean =
    element is JsonArray && element.all { it is JsonObject && "id" in it }

private fun byId(element: JsonElement?): Map<String, JsonElement> =
    (element as JsonArray).associateBy { (it as JsonObject).getValue("id").toString() }
