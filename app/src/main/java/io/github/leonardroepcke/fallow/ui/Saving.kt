package io.github.leonardroepcke.fallow.ui

import androidx.compose.runtime.saveable.Saver
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

fun <Value> jsonSaver(serializer: KSerializer<Value>): Saver<Value, String> =
    Saver(save = { Json.encodeToString(serializer, it) }, restore = { Json.decodeFromString(serializer, it) })

val routesSaver: Saver<List<Route>, String> = jsonSaver(ListSerializer(Route.serializer()))
