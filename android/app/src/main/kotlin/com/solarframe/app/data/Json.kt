package com.solarframe.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/** Tolerant readers: a missing or null field gives the default, so a newer server never crashes the app. */

internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject

internal fun JsonElement?.list(): List<JsonElement> = (this as? JsonArray) ?: emptyList()

internal fun JsonElement?.dbl(default: Double = 0.0): Double = (this as? JsonPrimitive)?.doubleOrNull ?: default

internal fun JsonElement?.dblOrNull(): Double? = (this as? JsonPrimitive)?.doubleOrNull

internal fun JsonElement?.int(default: Int = 0): Int {
    val p = this as? JsonPrimitive ?: return default
    return p.intOrNull ?: p.doubleOrNull?.toInt() ?: default
}

internal fun JsonElement?.str(default: String = ""): String {
    val p = this as? JsonPrimitive ?: return default
    return if (p.isString) p.content else default
}

internal fun JsonElement?.bool(default: Boolean = false): Boolean = (this as? JsonPrimitive)?.booleanOrNull ?: default

internal fun JsonElement?.strings(): List<String> = list().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }

internal fun JsonObject?.field(key: String): JsonElement? = this?.get(key)
