package com.asciicity.render

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class PaletteValidationException(
    message: String,
    cause: Throwable? = null,
) : IllegalArgumentException(message, cause)

class RenderPalette private constructor(
    private val colors: Map<String, Int>,
) {
    operator fun get(key: String): Int = colors[key]
        ?: throw PaletteValidationException("Missing palette key '$key'")

    fun colorOrFallback(key: String): Int = colors[key] ?: FALLBACK_RGBA

    companion object {
        const val FALLBACK_RGBA: Int = 0xFF00FFFF.toInt()

        fun parse(text: String, sourceName: String = "palette"): RenderPalette {
            val root = try {
                Json.parseToJsonElement(text)
            } catch (error: Exception) {
                throw PaletteValidationException("Malformed palette JSON in '$sourceName': ${error.message}", error)
            }
            if (root !is JsonObject) {
                throw PaletteValidationException("Palette '$sourceName' must contain a JSON object")
            }

            val parsed = linkedMapOf<String, Int>()
            for ((key, entry) in root) {
                if (entry !is JsonPrimitive || !entry.isString) {
                    throw PaletteValidationException("Palette key '$key' in '$sourceName' must be a hex color string")
                }
                parsed[key] = parseRgba(entry.content, key, sourceName)
            }

            for (requiredKey in PaletteKeys.REQUIRED) {
                if (requiredKey !in parsed) {
                    throw PaletteValidationException("Missing palette key '$requiredKey' in '$sourceName'")
                }
            }
            return RenderPalette(parsed.toMap())
        }

        private fun parseRgba(value: String, key: String, sourceName: String): Int {
            val digits = value.removePrefix("#")
            if (digits.length != 6 && digits.length != 8 || digits.any { !it.isDigit() && it.lowercaseChar() !in 'a'..'f' }) {
                throw PaletteValidationException(
                    "Palette key '$key' in '$sourceName' must use #RRGGBB or #RRGGBBAA, but was '$value'",
                )
            }
            val rgbaDigits = if (digits.length == 6) "${digits}FF" else digits
            return rgbaDigits.toLong(16).toInt()
        }
    }
}
