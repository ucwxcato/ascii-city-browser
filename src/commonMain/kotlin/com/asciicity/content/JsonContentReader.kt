package com.asciicity.content

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

internal object JsonContentReader {
    fun parseObject(text: String, source: String): JsonObjectView {
        val root = try {
            Json.parseToJsonElement(text)
        } catch (error: Exception) {
            throw ContentValidationException("$source:$: malformed JSON: ${error.message}", error)
        }
        return JsonObjectView(root, source, "$")
    }
}

internal class JsonObjectView(
    private val value: JsonElement,
    private val source: String,
    private val path: String,
) {
    val location: String
        get() = "$source:$path"

    private val fields: Map<String, JsonElement>

    init {
        if (value !is JsonObject) {
            throw ContentValidationException("$source:$path: expected a JSON object")
        }
        fields = value
    }

    fun rejectUnknown(allowed: Set<String>) {
        val unknown = fields.keys.firstOrNull { it !in allowed } ?: return
        throw ContentValidationException("$source:$path.$unknown: unknown field")
    }

    fun requiredString(name: String): String {
        val child = required(name)
        if (!child.isJsonString()) {
            throw ContentValidationException("$source:$path.$name: expected a string")
        }
        return (child as JsonPrimitive).content
    }

    fun optionalString(name: String): String? {
        val child = fields[name] ?: return null
        if (!child.isJsonString()) {
            throw ContentValidationException("$source:$path.$name: expected a string")
        }
        return (child as JsonPrimitive).content
    }

    fun requiredBoolean(name: String): Boolean {
        val child = required(name)
        return child.asBooleanOrThrow("$source:$path.$name: expected a boolean")
    }

    fun optionalBoolean(name: String, default: Boolean): Boolean {
        val child = fields[name] ?: return default
        return child.asBooleanOrThrow("$source:$path.$name: expected a boolean")
    }

    fun requiredInt(name: String): Int {
        val number = requiredNumber(name)
        if (number % 1.0 != 0.0 || number < Int.MIN_VALUE || number > Int.MAX_VALUE) {
            throw ContentValidationException("$source:$path.$name: expected an integer")
        }
        return number.toInt()
    }

    fun requiredDouble(name: String): Double = requiredNumber(name)

    fun optionalDouble(name: String, default: Double): Double = if (name in fields) requiredNumber(name) else default

    fun requiredObject(name: String): JsonObjectView = JsonObjectView(required(name), source, "$path.$name")

    fun optionalObject(name: String): JsonObjectView? {
        val child = fields[name] ?: return null
        return JsonObjectView(child, source, "$path.$name")
    }

    fun requiredArray(name: String): List<JsonValueView> {
        val array = required(name)
        if (array !is JsonArray) {
            throw ContentValidationException("$source:$path.$name: expected an array")
        }
        return array.mapIndexed { index, child -> JsonValueView(child, source, "$path.$name[$index]") }
    }

    fun optionalArray(name: String): List<JsonValueView> = if (name in fields) requiredArray(name) else emptyList()

    fun optionalStringArray(name: String): Set<String> {
        if (name !in fields) {
            return emptySet()
        }
        val values = requiredArray(name)
        val result = linkedSetOf<String>()
        for (value in values) {
            val text = value.asString()
            if (!result.add(text)) {
                throw ContentValidationException("${value.location}: duplicate value '$text'")
            }
        }
        return result
    }

    fun optionalStringList(name: String): List<String> {
        if (name !in fields) {
            return emptyList()
        }
        val values = requiredArray(name)
        val seen = mutableSetOf<String>()
        return values.map { value ->
            val text = value.asString()
            if (!seen.add(text)) {
                throw ContentValidationException("${value.location}: duplicate value '$text'")
            }
            text
        }
    }

    private fun required(name: String): JsonElement = fields[name]
        ?: throw ContentValidationException("$source:$path.$name: required field is missing")

    private fun requiredNumber(name: String): Double {
        val child = required(name)
        val number = child.numberOrNull()
            ?: throw ContentValidationException("$source:$path.$name: expected a number")
        if (!number.isFinite()) {
            throw ContentValidationException("$source:$path.$name: number must be finite")
        }
        return number
    }
}

internal class JsonValueView(
    private val value: JsonElement,
    private val source: String,
    private val path: String,
) {
    val location: String
        get() = "$source:$path"

    fun asObject(): JsonObjectView = JsonObjectView(value, source, path)

    fun asString(): String {
        if (!value.isJsonString()) {
            throw ContentValidationException("$source:$path: expected a string")
        }
        return (value as JsonPrimitive).content
    }
}

private fun JsonElement.isJsonString(): Boolean = this is JsonPrimitive && this.isString

private fun JsonElement.numberOrNull(): Double? {
    if (this !is JsonPrimitive || this.isString) return null
    return this.doubleOrNull
}

private fun JsonElement.asBooleanOrThrow(message: String): Boolean {
    if (this !is JsonPrimitive || this.isString) throw ContentValidationException(message)
    return this.booleanOrNull ?: throw ContentValidationException(message)
}
