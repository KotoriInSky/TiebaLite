package com.huanchengfly.tieba.post.api.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
data class PublisherConfBean(
    val data: JsonElement? = null,
) {
    /**
     * Extracts content declaration presets if the server provides them under `c/f/publisher/conf`.
     * Returns an empty list when the server omits them or uses an unrecognized structure, so the
     * caller can safely fall back to built-in defaults.
     */
    fun extractContentStatements(): List<String> {
        val root = data as? JsonObject ?: return emptyList()
        val collected = LinkedHashSet<String>()
        collectStatements(root, collected)
        return collected.toList()
    }

    private fun collectStatements(element: JsonElement, out: MutableSet<String>) {
        when (element) {
            is JsonObject -> {
                for ((key, value) in element) {
                    val lower = key.lowercase()
                    if (lower.contains("statement") || lower.contains("declaration")) {
                        extractLabels(value, out)
                    } else if (value is JsonObject || value is JsonArray) {
                        collectStatements(value, out)
                    }
                }
            }

            is JsonArray -> element.forEach { collectStatements(it, out) }
            else -> Unit
        }
    }

    private fun extractLabels(element: JsonElement, out: MutableSet<String>) {
        when (element) {
            is JsonPrimitive -> {
                val text = element.contentOrNull?.trim().orEmpty()
                if (text.length in 2..40 && text.none { it == '{' || it == '[' }) {
                    out += text
                }
            }

            is JsonArray -> element.forEach { extractLabels(it, out) }
            is JsonObject -> {
                val label = listOf("text", "title", "name", "content", "label", "statement")
                    .firstNotNullOfOrNull { k ->
                        (element[k] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                    }
                if (label != null && label.length in 2..40) {
                    out += label
                } else {
                    element.values.forEach { extractLabels(it, out) }
                }
            }
        }
    }
}
