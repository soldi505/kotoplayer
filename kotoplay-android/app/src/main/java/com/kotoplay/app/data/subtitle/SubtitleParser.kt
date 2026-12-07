package com.kotoplay.app.data.subtitle

object SubtitleParser {

    private val SRT_TIME_REGEX = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})"""
    )
    private val VTT_SHORT_TIME_REGEX = Regex(
        """(\d{2}):(\d{2})[.](\d{1,3})\s*-->\s*(\d{2}):(\d{2})[.](\d{1,3})"""
    )
    private val ASS_TAG_REGEX = Regex("""\{[^}]*\}""")
    private val ASS_DRAWING_REGEX = Regex("""\\p[1-9]""")
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val RUBY_RT_REGEX = Regex("""<rt>.*?</rt>|<rp>.*?</rp>""", RegexOption.IGNORE_CASE)

    fun parse(content: String, fileName: String = "subtitle"): SubtitleTrackData {
        val clean = content
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")

        val lower = fileName.lowercase()
        val format = when {
            lower.endsWith(".ass") || lower.endsWith(".ssa") || clean.contains("[Events]") -> SubtitleFormat.ASS
            lower.endsWith(".vtt") || clean.trimStart().startsWith("WEBVTT") -> SubtitleFormat.VTT
            lower.endsWith(".srt") || SRT_TIME_REGEX.containsMatchIn(clean) -> SubtitleFormat.SRT
            else -> SubtitleFormat.UNKNOWN
        }

        val rawCues = when (format) {
            SubtitleFormat.ASS -> parseAss(clean)
            SubtitleFormat.VTT -> parseVtt(clean)
            SubtitleFormat.SRT -> parseSrt(clean)
            SubtitleFormat.UNKNOWN -> parseSrt(clean)
        }

        val sorted = rawCues
            .filter { it.text.isNotBlank() && it.endMs >= it.startMs }
            .sortedBy { it.startMs }
            .mapIndexed { idx, cue -> cue.copy(index = idx) }

        return SubtitleTrackData(name = fileName, format = format, cues = sorted)
    }

    private fun parseSrt(content: String): List<SubtitleCue> {
        val blocks = content.split(Regex("""\n{2,}"""))
        val cues = mutableListOf<SubtitleCue>()
        for (block in blocks) {
            val lines = block.trim().lines()
            if (lines.isEmpty()) continue
            val timeLineIndex = lines.indexOfFirst { it.contains("-->") }
            if (timeLineIndex < 0) continue

            val match = SRT_TIME_REGEX.find(lines[timeLineIndex]) ?: continue
            val startMs = toMillis(
                match.groupValues[1].toLong(),
                match.groupValues[2].toLong(),
                match.groupValues[3].toLong(),
                padMillis(match.groupValues[4])
            )
            val endMs = toMillis(
                match.groupValues[5].toLong(),
                match.groupValues[6].toLong(),
                match.groupValues[7].toLong(),
                padMillis(match.groupValues[8])
            )
            val text = lines.drop(timeLineIndex + 1)
                .joinToString("\n")
                .let(::stripMarkup)
                .trim()

            if (text.isNotEmpty()) {
                cues.add(SubtitleCue(cues.size, startMs, endMs, text))
            }
        }
        return cues
    }

    private fun parseVtt(content: String): List<SubtitleCue> {
        val blocks = content.split(Regex("""\n{2,}"""))
        val cues = mutableListOf<SubtitleCue>()
        for (block in blocks) {
            val trimmed = block.trim()
            if (trimmed.isEmpty() ||
                trimmed.startsWith("WEBVTT") ||
                trimmed.startsWith("NOTE") ||
                trimmed.startsWith("STYLE")
            ) continue

            val lines = trimmed.lines()
            val timeLineIndex = lines.indexOfFirst { it.contains("-->") }
            if (timeLineIndex < 0) continue
            val timeLine = lines[timeLineIndex]

            val fullMatch = SRT_TIME_REGEX.find(timeLine)
            val (startMs, endMs) = if (fullMatch != null) {
                toMillis(
                    fullMatch.groupValues[1].toLong(),
                    fullMatch.groupValues[2].toLong(),
                    fullMatch.groupValues[3].toLong(),
                    padMillis(fullMatch.groupValues[4])
                ) to toMillis(
                    fullMatch.groupValues[5].toLong(),
                    fullMatch.groupValues[6].toLong(),
                    fullMatch.groupValues[7].toLong(),
                    padMillis(fullMatch.groupValues[8])
                )
            } else {
                val shortMatch = VTT_SHORT_TIME_REGEX.find(timeLine) ?: continue
                toMillis(
                    0L,
                    shortMatch.groupValues[1].toLong(),
                    shortMatch.groupValues[2].toLong(),
                    padMillis(shortMatch.groupValues[3])
                ) to toMillis(
                    0L,
                    shortMatch.groupValues[4].toLong(),
                    shortMatch.groupValues[5].toLong(),
                    padMillis(shortMatch.groupValues[6])
                )
            }

            val text = lines.drop(timeLineIndex + 1)
                .joinToString("\n")
                .let(::stripMarkup)
                .trim()

            if (text.isNotEmpty()) {
                cues.add(SubtitleCue(cues.size, startMs, endMs, text))
            }
        }
        return cues
    }

    private fun parseAss(content: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        var inEvents = false
        var startCol = 1
        var endCol = 2
        var styleCol = 3
        var textCol = 9
        var totalCols = 10

        for (rawLine in content.lines()) {
            val line = rawLine.trim()
            if (line.startsWith("[")) {
                inEvents = line.equals("[Events]", ignoreCase = true)
                continue
            }
            if (!inEvents) continue

            if (line.startsWith("Format:", ignoreCase = true)) {
                val cols = line.substringAfter(":").split(",").map { it.trim().lowercase() }
                totalCols = cols.size
                startCol = cols.indexOf("start").takeIf { it >= 0 } ?: 1
                endCol = cols.indexOf("end").takeIf { it >= 0 } ?: 2
                styleCol = cols.indexOf("style").takeIf { it >= 0 } ?: 3
                textCol = cols.indexOf("text").takeIf { it >= 0 } ?: (cols.size - 1)
                continue
            }

            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue
            val payload = line.substringAfter(":").trimStart()
            val parts = payload.split(",", limit = totalCols)
            if (parts.size <= maxOf(startCol, endCol, textCol)) continue

            val rawText = parts[textCol]
            // Ignora comandos de desenho vetorial ASS ({\p1}...)
            if (ASS_DRAWING_REGEX.containsMatchIn(rawText)) continue

            val startMs = parseAssTime(parts[startCol].trim()) ?: continue
            val endMs = parseAssTime(parts[endCol].trim()) ?: continue
            val style = parts.getOrNull(styleCol)?.trim()

            val cleaned = rawText
                .replace(ASS_TAG_REGEX, "")
                .replace("\\N", "\n")
                .replace("\\n", "\n")
                .replace("\\h", " ")
                .trim()

            if (cleaned.isNotEmpty()) {
                cues.add(SubtitleCue(cues.size, startMs, endMs, cleaned, style))
            }
        }
        return cues
    }

    private fun parseAssTime(value: String): Long? {
        // h:mm:ss.cc (centésimos de segundo)
        val parts = value.split(":")
        if (parts.size != 3) return null
        val h = parts[0].toLongOrNull() ?: return null
        val m = parts[1].toLongOrNull() ?: return null
        val secParts = parts[2].split(".")
        val s = secParts[0].toLongOrNull() ?: return null
        val frac = secParts.getOrNull(1) ?: "0"
        val ms = when (frac.length) {
            1 -> frac.toLongOrNull()?.times(100L) ?: 0L
            2 -> frac.toLongOrNull()?.times(10L) ?: 0L
            else -> frac.take(3).toLongOrNull() ?: 0L
        }
        return toMillis(h, m, s, ms)
    }

    /**
     * Limpa tags ASS/HTML de legendas embutidas vindas do ExoPlayer (onCues).
     */
    fun cleanInlineText(raw: String): String {
        return raw
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .replace("\\N", "\n")
            .replace("\\n", "\n")
            .replace("\\h", " ")
            .let(::stripMarkup)
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }

    private fun stripMarkup(text: String): String {
        return text
            .replace(RUBY_RT_REGEX, "")
            .replace(ASS_TAG_REGEX, "")
            .replace(HTML_TAG_REGEX, "")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
    }

    private fun padMillis(raw: String): Long = when (raw.length) {
        1 -> raw.toLong() * 100L
        2 -> raw.toLong() * 10L
        else -> raw.take(3).toLong()
    }

    private fun toMillis(h: Long, m: Long, s: Long, ms: Long): Long =
        ((h * 3600L) + (m * 60L) + s) * 1000L + ms
}
