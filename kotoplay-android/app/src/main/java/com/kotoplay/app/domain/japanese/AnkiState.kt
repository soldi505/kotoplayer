package com.kotoplay.app.domain.japanese

import androidx.compose.ui.graphics.Color

/**
 * Estado de conhecimento de uma palavra no Anki.
 *
 * - NEW: está no Anki mas nunca foi estudada (type 0)
 * - LEARNING: em aprendizado / reaprendizado (type 1 ou 3)
 * - YOUNG: em revisão com intervalo < 21 dias
 * - MATURE: em revisão com intervalo >= 21 dias (bem conhecida)
 * - SUSPENDED: suspensa/enterrada no Anki
 */
enum class AnkiState(val label: String, val color: Color) {
    NEW("Nova", Color(0xFF9BA3B4)),
    LEARNING("Aprendendo", Color(0xFFE8544E)),
    YOUNG("Young", Color(0xFFF0B44C)),
    MATURE("Mature", Color(0xFF3CC6A0)),
    SUSPENDED("Suspensa", Color(0xFF6B7385));

    /** Considerada "conhecida" para a % do episódio? */
    val isKnown: Boolean
        get() = this == YOUNG || this == MATURE

    companion object {
        fun fromDb(value: String): AnkiState = when (value.uppercase()) {
            "LEARNING" -> LEARNING
            "YOUNG" -> YOUNG
            "MATURE" -> MATURE
            "SUSPENDED" -> SUSPENDED
            else -> NEW
        }

        /**
         * Classifica um card do Anki a partir dos campos do banco (.anki2 / .apkg).
         * @param type 0=new, 1=learn, 2=review, 3=relearn
         * @param queue 0=new, 1=learn, 2=review, 3=daylearn, -1/-2/-3=suspensa/enterrada
         * @param ivl intervalo em dias (negativo = segundos, usado em learning)
         */
        fun classify(type: Int, queue: Int, ivl: Int): AnkiState {
            if (queue < 0) return SUSPENDED
            if (type == 0 || queue == 0) return NEW
            if (type == 1 || type == 3 || queue == 1 || queue == 3) return LEARNING
            // type == 2 (review)
            if (ivl < 0) return LEARNING
            return if (ivl >= 21) MATURE else YOUNG
        }

        /** Classifica a partir de intervalo/reps (usado em CSV/JSON e AnkiDroid). */
        fun classifyFromInterval(intervalDays: Int, reps: Int): AnkiState {
            if (reps <= 0) return NEW
            if (intervalDays <= 0) return LEARNING
            return if (intervalDays >= 21) MATURE else YOUNG
        }
    }
}

/** Estatísticas de palavras conhecidas de um episódio/vídeo. */
data class EpisodeWordStats(
    val total: Int = 0,
    val mature: Int = 0,
    val young: Int = 0,
    val learning: Int = 0,
    val newWords: Int = 0,
    val unknown: Int = 0
) {
    val known: Int get() = mature + young
    val notKnown: Int get() = total - known
    val knownPercent: Int get() = if (total <= 0) 0 else (known * 100 / total).coerceIn(0, 100)
    val isReady: Boolean get() = total > 0
}
