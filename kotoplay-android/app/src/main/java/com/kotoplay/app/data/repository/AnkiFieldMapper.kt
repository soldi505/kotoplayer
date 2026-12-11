package com.kotoplay.app.data.repository

import com.kotoplay.app.domain.japanese.KanaUtils
import java.text.Normalizer
import java.util.Locale

private val ANKI_CLOZE_REGEX = Regex("""\{\{c\d+::(.*?)(?:::[^}]+)?\}\}""")

/** Fields selected from one Anki note for subtitle matching. */
internal data class AnkiNoteFieldValues(
    val expression: String,
    val reading: String
)

/**
 * Maps a note using its model's field names instead of assuming that the first two fields
 * always contain a word and a reading. Anki decks frequently put meanings, furigana, or
 * sentences before/after the vocabulary fields.
 */
internal fun selectAnkiNoteFields(
    fieldNames: List<String>,
    rawValues: List<String>
): AnkiNoteFieldValues {
    if (rawValues.isEmpty()) return AnkiNoteFieldValues("", "")

    val values = rawValues.map(::cleanAnkiField)
    val names = values.indices.map { index ->
        fieldNames.getOrNull(index).orEmpty()
            .lowercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() }
    }

    val expressionIndex = values.indices
        .filter { values[it].isNotBlank() && containsJapanese(values[it]) }
        .maxByOrNull { expressionFieldScore(names.getOrElse(it) { "" }) }
        ?.takeIf { expressionFieldScore(names.getOrElse(it) { "" }) > 0 }
        ?: values.indices.firstOrNull {
            values[it].isNotBlank() &&
                containsJapanese(values[it]) &&
                isExpressionFallbackField(names.getOrElse(it) { "" })
        }
        ?: return AnkiNoteFieldValues("", "")

    val expression = cleanAnkiExpression(rawValues[expressionIndex])
    if (expression.isBlank() || !containsJapanese(expression)) {
        return AnkiNoteFieldValues("", "")
    }

    val namedReadingIndex = values.indices
        .filter { it != expressionIndex && extractKanaReading(values[it]).isNotBlank() }
        .maxByOrNull { readingFieldScore(names.getOrElse(it) { "" }) }
        ?.takeIf { readingFieldScore(names.getOrElse(it) { "" }) > 0 }
    val fallbackReadingIndex = if (namedReadingIndex == null) {
        (expressionIndex + 1 until values.size)
            .firstOrNull {
                extractKanaReading(values[it]).isNotBlank() &&
                    isReadingFallbackField(names.getOrElse(it) { "" })
            }
    } else {
        null
    }
    val readingIndex = namedReadingIndex ?: fallbackReadingIndex
    val reading = readingIndex?.let { extractKanaReading(values[it]) }.orEmpty()

    return AnkiNoteFieldValues(expression, reading)
}

/** Removes HTML and Anki media markup while keeping readable text. */
internal fun cleanAnkiField(raw: String): String {
    var text = raw
        .replace(Regex("(?is)<!--.*?-->"), " ")
        .replace(Regex("(?is)<(?:script|style)\\b[^>]*>.*?</(?:script|style)>"), " ")
        // Ruby annotations are not part of the vocabulary spelling.
        .replace(Regex("(?is)<(?:rt|rp)\\b[^>]*>.*?</(?:rt|rp)>"), "")
        .replace(Regex("(?i)<br\\s*/?>"), " ")
        .replace(Regex("(?i)</?(?:div|p|li|tr|h[1-6])\\b[^>]*>"), " ")
        .replace(Regex("(?is)<[^>]+>"), "")
        .replace(Regex("""(?i)\[sound:[^\]]*\]"""), " ")
        .replace(ANKI_CLOZE_REGEX) { it.groupValues[1] }

    text = text
        .replace("&nbsp;", " ", ignoreCase = true)
        .replace("&amp;", "&", ignoreCase = true)
        .replace("&lt;", "<", ignoreCase = true)
        .replace("&gt;", ">", ignoreCase = true)
        .replace("&quot;", "\"", ignoreCase = true)
        .replace("&apos;", "'", ignoreCase = true)
        .replace("&#39;", "'", ignoreCase = true)

    text = decodeNumericHtmlEntities(text)
    return text.replace(Regex("\\s+"), " ").trim()
}

/** Strips common Anki/Yomichan furigana notation from the expression key. */
internal fun cleanAnkiExpression(raw: String): String = Normalizer.normalize(
    cleanAnkiField(raw)
        .replace(Regex("""\[(.*?)\]|\((.*?)\)|（(.*?)）""")) { match ->
            val annotation = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty()
            if (annotation.isNotBlank() && annotation.all(::isKana)) "" else match.value
        }
        .replace(Regex("\\s+"), " ")
        .trim(),
    Normalizer.Form.NFKC
)

/** Query aliases used for matching kanji, hiragana, and katakana forms. */
internal fun ankiLookupAliases(raw: String): List<String> {
    val cleaned = Normalizer.normalize(cleanAnkiExpression(raw), Normalizer.Form.NFKC).trim()
    if (cleaned.isBlank()) return emptyList()
    return listOf(cleaned, KanaUtils.katakanaToHiragana(cleaned)).distinct()
}

private fun isReadingFallbackField(name: String): Boolean {
    if (name.isBlank()) return true
    val excluded = listOf(
        "meaning", "definition", "translation", "sentence", "audio", "sound",
        "picture", "image", "note", "description", "example", "extra"
    )
    return excluded.none(name::contains)
}

private fun isExpressionFallbackField(name: String): Boolean {
    if (name.isBlank()) return true
    val excluded = listOf(
        "reading", "kana", "furigana", "meaning", "definition", "translation",
        "sentence", "audio", "sound", "picture", "image", "frequency", "pitch",
        "note", "description", "example", "extra"
    )
    return excluded.none(name::contains)
}

private fun expressionFieldScore(name: String): Int {
    if (name.isBlank()) return 0
    val excluded = listOf(
        "reading", "kana", "furigana", "meaning", "definition", "translation",
        "sentence", "audio", "sound", "picture", "image", "frequency", "pitch",
        "note", "description", "example", "extra"
    )
    if (excluded.any(name::contains)) return 0

    return when {
        "expression" in name -> 100
        "vocabulary" in name -> 95
        name == "word" || name.startsWith("word") -> 90
        "japanese" in name -> 85
        name == "term" || name.startsWith("term") -> 80
        name == "target" -> 75
        name == "front" -> 70
        name == "question" -> 65
        name == "kanji" -> 60
        else -> 0
    }
}

private fun readingFieldScore(name: String): Int = when {
    name.isBlank() -> 0
    "wordreading" in name -> 100
    name == "reading" -> 95
    name.endsWith("reading") -> 90
    name == "kana" || name.endsWith("kana") -> 85
    "yomikata" in name -> 80
    "pronunciation" in name -> 75
    "furigana" in name -> 70
    else -> 0
}

internal fun containsJapanese(value: String): Boolean = value.any {
    KanaUtils.isKanji(it) || KanaUtils.isHiragana(it) || KanaUtils.isKatakana(it)
}

private fun extractKanaReading(value: String): String {
    val text = cleanAnkiField(value)
    val start = text.indexOfFirst(::isKana)
    if (start < 0) return ""
    val end = text.indexOfFirstFrom(start) { !isKana(it) }.let { if (it < 0) text.length else it }
    return text.substring(start, end)
}

private inline fun String.indexOfFirstFrom(startIndex: Int, predicate: (Char) -> Boolean): Int {
    for (index in startIndex until length) {
        if (predicate(this[index])) return index
    }
    return -1
}

private fun isKana(char: Char): Boolean =
    KanaUtils.isHiragana(char) || KanaUtils.isKatakana(char)

private fun decodeNumericHtmlEntities(value: String): String =
    value.replace(Regex("&#(?:x([0-9a-fA-F]+)|(\\d+));")) { match ->
        val codePoint = match.groups[1]?.value?.toIntOrNull(16)
            ?: match.groups[2]?.value?.toIntOrNull()
        if (codePoint != null && Character.isValidCodePoint(codePoint)) {
            String(Character.toChars(codePoint))
        } else {
            match.value
        }
    }
