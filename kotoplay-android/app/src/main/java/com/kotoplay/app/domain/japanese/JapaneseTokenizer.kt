package com.kotoplay.app.domain.japanese

/**
 * Um token renderizável na barra de legendas interativas.
 */
data class SubtitleToken(
    val surface: String,
    val startIndex: Int,
    val endIndex: Int,
    val reading: String? = null,
    val baseForm: String? = null,
    val isKnown: Boolean = false,
    val isPunctuation: Boolean = false
)

/**
 * Tokenizador estilo jidoujisho/Yomitan: usa longest-match guloso contra o dicionário
 * offline (incluindo desconjugação de verbos/adjetivos) e gera furigana para tokens com kanji.
 */
object JapaneseTokenizer {

    private const val MAX_WINDOW = 10

    suspend fun tokenize(
        text: String,
        lookupExists: suspend (candidates: List<String>) -> Map<String, Pair<String, String>>
        // retorna map: term -> (reading, rules)
    ): List<SubtitleToken> {
        if (text.isEmpty()) return emptyList()
        val tokens = mutableListOf<SubtitleToken>()
        var i = 0

        while (i < text.length) {
            val ch = text[i]
            if (KanaUtils.isPunctuation(ch)) {
                tokens.add(
                    SubtitleToken(
                        surface = ch.toString(),
                        startIndex = i,
                        endIndex = i + 1,
                        isPunctuation = true
                    )
                )
                i++
                continue
            }

            // Coleta todas as substrings de tamanho MAX_WINDOW..1 e suas formas desconjugadas
            val maxLen = minOf(MAX_WINDOW, text.length - i)
            var matchedToken: SubtitleToken? = null

            for (len in maxLen downTo 1) {
                val sub = text.substring(i, i + len)
                if (sub.any { KanaUtils.isPunctuation(it) }) continue

                val candidates = JapaneseDeinflector.deinflect(sub, maxDepth = 4)
                val lookupKeys = candidates.flatMap { c ->
                    val hira = KanaUtils.katakanaToHiragana(c.term)
                    if (hira != c.term) listOf(c.term, hira) else listOf(c.term)
                }.distinct()

                val found = lookupExists(lookupKeys)
                if (found.isNotEmpty()) {
                    // Escolhe o candidato compatível (preferindo match exato / menor cadeia)
                    val best = candidates.firstOrNull { cand ->
                        val hit = found[cand.term] ?: found[KanaUtils.katakanaToHiragana(cand.term)]
                        hit != null && (cand.reasons.isEmpty() || JapaneseDeinflector.matchesRules(hit.second, cand.expectedRules))
                    } ?: continue

                    val hit = found[best.term] ?: found[KanaUtils.katakanaToHiragana(best.term)]!!
                    val furigana = if (KanaUtils.containsKanji(sub)) {
                        computeSurfaceReading(sub, best.term, hit.first)
                    } else null

                    matchedToken = SubtitleToken(
                        surface = sub,
                        startIndex = i,
                        endIndex = i + len,
                        reading = furigana,
                        baseForm = best.term,
                        isKnown = true
                    )
                    break
                }
            }

            if (matchedToken != null) {
                tokens.add(matchedToken)
                i = matchedToken.endIndex
            } else {
                // Fallback: agrupa katakana ou ASCII contíguo, ou avança 1 caractere
                val end = when {
                    KanaUtils.isKatakana(ch) -> {
                        var j = i + 1
                        while (j < text.length && KanaUtils.isKatakana(text[j])) j++
                        j
                    }
                    ch.code in 0x30..0x7A && ch.isLetterOrDigit() -> {
                        var j = i + 1
                        while (j < text.length && text[j].code in 0x30..0x7A && text[j].isLetterOrDigit()) j++
                        j
                    }
                    else -> i + 1
                }
                tokens.add(
                    SubtitleToken(
                        surface = text.substring(i, end),
                        startIndex = i,
                        endIndex = end,
                        isKnown = false
                    )
                )
                i = end
            }
        }
        return tokens
    }

    /**
     * Deriva a leitura aproximada da forma conjugada (ex: surface="忘れない", base="忘れる", baseReading="わすれる" -> "わすれない").
     */
    private fun computeSurfaceReading(surface: String, baseForm: String, baseReading: String): String {
        if (baseReading.isBlank()) return ""
        if (surface == baseForm) return baseReading

        // Prefixo de kanji/kana em comum entre surface e baseForm
        var kanjiEnd = 0
        while (kanjiEnd < surface.length && kanjiEnd < baseForm.length && surface[kanjiEnd] == baseForm[kanjiEnd]) {
            kanjiEnd++
        }
        val baseSuffix = baseForm.substring(kanjiEnd)
        val surfaceSuffix = surface.substring(kanjiEnd)
        if (baseSuffix.isNotEmpty() && baseReading.endsWith(baseSuffix)) {
            val stemReading = baseReading.substring(0, baseReading.length - baseSuffix.length)
            return stemReading + surfaceSuffix
        }
        return baseReading
    }
}
