package com.kotoplay.app.data.subtitle

data class SubtitleCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val rawStyle: String? = null
)

data class SubtitleTrackData(
    val name: String,
    val format: SubtitleFormat,
    val cues: List<SubtitleCue>
)

enum class SubtitleFormat {
    SRT, VTT, ASS, UNKNOWN
}

/**
 * Busca a legenda ativa usando busca binária considerando o deslocamento (offsetMs).
 */
fun List<SubtitleCue>.findActiveIndex(positionMs: Long, offsetMs: Long = 0L): Int {
    if (isEmpty()) return -1
    val adjusted = positionMs - offsetMs
    // Pode haver sobreposição em arquivos .ass; procuramos a última iniciada <= adjusted e ainda ativa
    var low = 0
    var high = lastIndex
    var candidate = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (this[mid].startMs <= adjusted) {
            candidate = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    if (candidate >= 0 && adjusted <= this[candidate].endMs) return candidate
    // Verifica algumas entradas anteriores em caso de cues sobrepostas
    var back = candidate - 1
    while (back >= 0 && back >= candidate - 5) {
        if (adjusted in this[back].startMs..this[back].endMs) return back
        back--
    }
    return -1
}

fun formatTimestamp(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L)) / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
