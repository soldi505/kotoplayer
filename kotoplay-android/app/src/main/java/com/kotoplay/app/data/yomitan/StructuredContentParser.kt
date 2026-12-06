package com.kotoplay.app.data.yomitan

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Converte entradas de glossário do Yomitan/Yomichan (strings simples, objetos "text",
 * ou "structured-content" usados pelo Jitendex / JMdict v3) em linhas de texto limpas.
 */
object StructuredContentParser {

    fun extractGlossary(glossaryArray: JsonArray): List<String> {
        val result = mutableListOf<String>()
        for (item in glossaryArray) {
            when (item) {
                is JsonPrimitive -> {
                    val text = item.contentOrNull?.trim().orEmpty()
                    if (text.isNotEmpty()) result.add(text)
                }
                is JsonObject -> {
                    val type = (item["type"] as? JsonPrimitive)?.contentOrNull
                    when (type) {
                        "text" -> {
                            val text = (item["text"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                            if (text.isNotEmpty()) result.add(text)
                        }
                        "structured-content" -> {
                            val sb = StringBuilder()
                            flattenNode(item["content"], sb)
                            sb.toString()
                                .lines()
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                                .forEach { result.add(it) }
                        }
                        "image" -> { /* ignora imagens inline no glossário compacto */ }
                        else -> {
                            val sb = StringBuilder()
                            flattenNode(item, sb)
                            val line = sb.toString().trim()
                            if (line.isNotEmpty()) result.add(line)
                        }
                    }
                }
                is JsonArray -> {
                    val sb = StringBuilder()
                    flattenNode(item, sb)
                    val line = sb.toString().trim()
                    if (line.isNotEmpty()) result.add(line)
                }
            }
        }
        return result.distinct()
    }

    private fun flattenNode(node: JsonElement?, sb: StringBuilder) {
        if (node == null) return
        when (node) {
            is JsonPrimitive -> {
                val content = node.contentOrNull
                if (!content.isNullOrEmpty()) sb.append(content)
            }
            is JsonArray -> {
                for (child in node) {
                    flattenNode(child, sb)
                }
            }
            is JsonObject -> {
                val tag = (node["tag"] as? JsonPrimitive)?.contentOrNull?.lowercase()
                if (tag == "rt" || tag == "rp") {
                    // Oculta furigana duplicado dentro de structured-content para manter legibilidade
                    return
                }
                if (tag == "br") {
                    sb.append('\n')
                    return
                }
                val isBlock = tag in setOf("li", "div", "p", "tr")
                if (tag == "li" && sb.isNotEmpty() && sb.last() != '\n') {
                    sb.append('\n')
                }
                flattenNode(node["content"], sb)
                if (isBlock && sb.isNotEmpty() && sb.last() != '\n') {
                    sb.append('\n')
                }
            }
        }
    }
}
