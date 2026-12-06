package com.kotoplay.app.domain.japanese

object KanaUtils {

    private val SMALL_YOOON = setOf(
        'ゃ', 'ゅ', 'ょ', 'ぁ', 'ぃ', 'ぅ', 'ぇ', 'ぉ', 'ゎ',
        'ャ', 'ュ', 'ョ', 'ァ', 'ィ', 'ゥ', 'ェ', 'ォ', 'ヮ'
    )

    private val PUNCTUATION = setOf(
        '。', '、', '！', '？', '!', '?', '「', '」', '『', '』',
        '（', '）', '(', ')', '…', '・', '〜', '～', '―', '—',
        '　', ' ', '\t', '\n', '\r', '：', ':', '；', ';',
        '【', '】', '《', '》', '〈', '〉', '♪', '♫', '"', '\'', '“', '”',
        ',', '.', '-', '/', '゠'
    )

    fun isKanji(c: Char): Boolean {
        val code = c.code
        return (code in 0x4E00..0x9FFF) ||
            (code in 0x3400..0x4DBF) ||
            (code in 0xF900..0xFAFF) ||
            c == '々' || c == 'ヶ' || c == '〆'
    }

    fun isHiragana(c: Char): Boolean {
        val code = c.code
        return code in 0x3041..0x3096 || c == 'ー'
    }

    fun isKatakana(c: Char): Boolean {
        val code = c.code
        return (code in 0x30A1..0x30FA) || c == 'ー' || c == 'ヴ'
    }

    fun isPunctuation(c: Char): Boolean = c in PUNCTUATION

    fun containsKanji(text: String): Boolean = text.any { isKanji(it) }

    fun katakanaToHiragana(text: String): String {
        val sb = StringBuilder(text.length)
        for (c in text) {
            val code = c.code
            if (code in 0x30A1..0x30F6) {
                sb.append((code - 0x60).toChar())
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    fun hiraganaToKatakana(text: String): String {
        val sb = StringBuilder(text.length)
        for (c in text) {
            val code = c.code
            if (code in 0x3041..0x3096) {
                sb.append((code + 0x60).toChar())
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    /**
     * Divide uma leitura em hiragana/katakana em moras (拍) para desenhar o Pitch Accent.
     * Combinações com pequenos ゃ/ゅ/ょ/ぁ/ぃ/ぅ/ぇ/ぉ formam 1 mora com o caractere anterior.
     */
    fun splitMoras(reading: String): List<String> {
        if (reading.isEmpty()) return emptyList()
        val moras = mutableListOf<String>()
        for (c in reading) {
            if (c in SMALL_YOOON && moras.isNotEmpty()) {
                moras[moras.lastIndex] = moras.last() + c
            } else {
                moras.add(c.toString())
            }
        }
        return moras
    }

    /**
     * Retorna o rótulo do padrão de Pitch Accent (estilo Kanjium / Tóquio).
     */
    fun pitchTypeLabel(position: Int, moraCount: Int): String = when {
        position == 0 -> "Heiban 平板 [0]"
        position == 1 -> "Atamadaka 頭高 [1]"
        position == moraCount -> "Odaka 尾高 [$position]"
        position in 2 until moraCount -> "Nakadaka 中高 [$position]"
        else -> "[$position]"
    }

    /**
     * Calcula se cada mora (incluindo a partícula final no índice `moraCount`) é alta (true) ou baixa (false).
     */
    fun pitchHighFlags(position: Int, moraCount: Int): List<Boolean> {
        if (moraCount <= 0) return emptyList()
        return (0..moraCount).map { i ->
            when (position) {
                0 -> i >= 1 // L H H H (H)
                1 -> i == 0 // H L L L (L)
                else -> i in 1 until position // L H ... H L (L)
            }
        }
    }

    fun extractKanjiChars(text: String): List<String> {
        val result = LinkedHashSet<String>()
        for (c in text) {
            if (isKanji(c) && c != '々') {
                result.add(c.toString())
            }
        }
        return result.toList()
    }
}
