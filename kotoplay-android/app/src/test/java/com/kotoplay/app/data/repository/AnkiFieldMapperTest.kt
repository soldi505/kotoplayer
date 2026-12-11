package com.kotoplay.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnkiFieldMapperTest {

    @Test
    fun selectsKaishiWordAndExtractsKanaReadingFromNamedFields() {
        val fieldNames = listOf(
            "Word", "Word Reading", "Word Meaning", "Word Furigana", "Word Audio",
            "Sentence", "Sentence Meaning", "Sentence Furigana", "Sentence Audio",
            "Notes", "Pitch Accent", "Pitch Accent Notes", "Frequency", "Picture"
        )
        val values = listOf(
            "私",
            "わたし",
            "I (polite, general)",
            "私[わたし]",
            "[sound:私_ワタシ.mp3]",
            "<b>私</b>はアンです。",
            "I am Ann.",
            "私[わたし]はアンです。",
            "[sound:sentence.mp3]",
            "",
            "ワタシ",
            "",
            "19",
            "<img src=\"picture.webp\">"
        )

        assertEquals(
            AnkiNoteFieldValues(expression = "私", reading = "わたし"),
            selectAnkiNoteFields(fieldNames, values)
        )
    }

    @Test
    fun usesJapaneseBackWhenFrontIsAnEnglishTranslation() {
        assertEquals(
            AnkiNoteFieldValues(expression = "日本語", reading = "にほんご"),
            selectAnkiNoteFields(
                fieldNames = listOf("Front", "Back", "Reading"),
                rawValues = listOf("Japanese language", "日本語", "にほんご")
            )
        )
    }

    @Test
    fun skipsWelcomeCardsWithoutJapaneseVocabulary() {
        val result = selectAnkiNoteFields(
            fieldNames = listOf("Word", "Word Reading", "Word Meaning", "Sentence", "Notes"),
            rawValues = listOf(
                "Welcome to Kaishi 1.5k!", "", "Read the instructions first.",
                "Kaishi (開始) is a modular deck.", "The title is 開始."
            )
        )

        assertEquals("", result.expression)
    }

    @Test
    fun removesHtmlMediaAndInlineFuriganaFromExpressionKeys() {
        assertEquals("日本語 & ことば", cleanAnkiField("<b>日本語</b><br> &amp; ことば"))
        assertEquals("私", cleanAnkiExpression("<ruby>私<rt>わたし</rt></ruby>[わたし]"))
        assertEquals("さん", selectAnkiNoteFields(listOf("Word", "Word Reading"), listOf("さん", "さん (used with adults)")).reading)
    }

    @Test
    fun stripsClozeMarkupWithoutBreakingJapaneseSubtitleLookup() {
        assertEquals("日本語を勉強する", cleanAnkiField("{{c1::日本語::にほんご}}を勉強する"))
        assertEquals("日本語", cleanAnkiField("{{c2::日本語}}"))
        assertEquals(listOf("日本語"), ankiLookupAliases("{{c1::日本語::にほんご}}"))
    }

    @Test
    fun lookupAliasesMatchHiraganaAndKatakana() {
        assertEquals(listOf("ワタシ", "わたし"), ankiLookupAliases("ワタシ"))
        assertTrue(ankiLookupAliases("私[わたし]").contains("私"))
    }
}
