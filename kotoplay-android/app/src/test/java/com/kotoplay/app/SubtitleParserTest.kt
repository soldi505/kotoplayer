package com.kotoplay.app

import com.kotoplay.app.data.subtitle.SubtitleFormat
import com.kotoplay.app.data.subtitle.SubtitleParser
import com.kotoplay.app.data.subtitle.findActiveIndex
import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleParserTest {

    @Test
    fun parsesSrtCorrectly() {
        val srt = """
            1
            00:00:01,500 --> 00:00:04,200
            もうすぐ電車が来るよ。

            2
            00:00:05,000 --> 00:00:08,750
            <i>ちょっと待って！</i>
        """.trimIndent()

        val track = SubtitleParser.parse(srt, "ep01.srt")
        assertEquals(SubtitleFormat.SRT, track.format)
        assertEquals(2, track.cues.size)
        assertEquals(1500L, track.cues[0].startMs)
        assertEquals(4200L, track.cues[0].endMs)
        assertEquals("もうすぐ電車が来るよ。", track.cues[0].text)
        assertEquals("ちょっと待って！", track.cues[1].text)
        assertEquals(0, track.cues.findActiveIndex(2000L))
        assertEquals(-1, track.cues.findActiveIndex(4500L))
        assertEquals(1, track.cues.findActiveIndex(6000L))
    }

    @Test
    fun parsesAssStrippingOverrideTags() {
        val ass = """
            [Script Info]
            Title: Test

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.50,0:00:06.10,Default,,0,0,0,,{\an8\fad(100,100)}雨が降ってきた\Nみたいだね。
            Dialogue: 0,0:00:07.00,0:00:09.00,Signs,,0,0,0,,{\p1}m 0 0 l 10 10
        """.trimIndent()

        val track = SubtitleParser.parse(ass, "ep01.ass")
        assertEquals(SubtitleFormat.ASS, track.format)
        assertEquals(1, track.cues.size)
        assertEquals(2500L, track.cues[0].startMs)
        assertEquals(6100L, track.cues[0].endMs)
        assertEquals("雨が降ってきた\nみたいだね。", track.cues[0].text)
    }

    @Test
    fun parsesVttWithShortTimestamps() {
        val vtt = """
            WEBVTT

            00:10.250 --> 00:13.500
            <ruby>電車<rt>でんしゃ</rt></ruby>が来る
        """.trimIndent()

        val track = SubtitleParser.parse(vtt, "video.vtt")
        assertEquals(SubtitleFormat.VTT, track.format)
        assertEquals(1, track.cues.size)
        assertEquals(10250L, track.cues[0].startMs)
        assertEquals("電車が来る", track.cues[0].text)
    }
}
