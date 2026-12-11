package com.kotoplay.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class ExternalSubtitlesCodecTest {
    @Test
    fun historyChoicesRoundTripWithNonAsciiNamesAndQueryStrings() {
        val choices = listOf(
            ExternalSubHint("https://media.example/subtitles?id=12&lang=ja", "日本語・字幕.srt"),
            ExternalSubHint("content://provider/sub/2", "Legenda PT")
        )

        assertEquals(choices, ExternalSubtitlesCodec.decode(ExternalSubtitlesCodec.encode(choices)))
    }

    @Test
    fun malformedHistoryValueFallsBackToNoChoices() {
        assertEquals(emptyList<ExternalSubHint>(), ExternalSubtitlesCodec.decode("not-json"))
        assertEquals(emptyList<ExternalSubHint>(), ExternalSubtitlesCodec.decode(null))
    }
}
