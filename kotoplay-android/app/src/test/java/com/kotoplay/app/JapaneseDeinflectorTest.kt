package com.kotoplay.app

import com.kotoplay.app.domain.japanese.JapaneseDeinflector
import com.kotoplay.app.domain.japanese.KanaUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JapaneseDeinflectorTest {

    @Test
    fun deinflectsCommonVerbForms() {
        val cases = mapOf(
            "急ごう" to "急ぐ",
            "待って" to "待つ",
            "置いた" to "置く",
            "忘れちゃった" to "忘れる",
            "入れていた" to "入れる",
            "降ってきた" to "降る",
            "持ってきていない" to "持つ",
            "買える" to "買う",
            "入れば" to "入る",
            "飲みたい" to "飲む",
            "読んでいた" to "読む",
            "勉強すれば" to "勉強する",
            "話せる" to "話す",
            "止んだ" to "止む",
            "揺れていて" to "揺れる",
            "難しく" to "難しい",
            "忘れない" to "忘れる",
            "行った" to "行く"
        )

        for ((conjugated, expectedBase) in cases) {
            val candidates = JapaneseDeinflector.deinflect(conjugated).map { it.term }
            assertTrue(
                "Esperado '$expectedBase' ao desconjugar '$conjugated', obtido: $candidates",
                expectedBase in candidates
            )
        }
    }

    @Test
    fun splitsMorasAndComputesPitchFlags() {
        assertEquals(listOf("きょ", "う"), KanaUtils.splitMoras("きょう"))
        assertEquals(listOf("で", "ん", "しゃ"), KanaUtils.splitMoras("でんしゃ"))
        // Heiban [0] em 3 moras: L H H (H)
        assertEquals(listOf(false, true, true, true), KanaUtils.pitchHighFlags(0, 3))
        // Atamadaka [1] em 3 moras: H L L (L)
        assertEquals(listOf(true, false, false, false), KanaUtils.pitchHighFlags(1, 3))
    }
}
