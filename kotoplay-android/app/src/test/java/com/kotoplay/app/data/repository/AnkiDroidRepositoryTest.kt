package com.kotoplay.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnkiDroidRepositoryTest {

    @Test
    fun blankDeckMeansAllDecksAndNamedDeckIsQuoted() {
        assertNull(buildAnkiDroidDeckQuery("  "))
        assertEquals("deck:\"Japanese::Core\"", buildAnkiDroidDeckQuery(" Japanese::Core "))
    }

    @Test
    fun selectsTheFirstOrNamedFieldCaseInsensitively() {
        val names = listOf("Expression", "Reading", "Meaning")

        assertEquals(0, selectAnkiDroidFieldIndex(names, ""))
        assertEquals(1, selectAnkiDroidFieldIndex(names, "reading"))
        assertEquals(-1, selectAnkiDroidFieldIndex(names, "Unknown"))
    }

    @Test
    fun stripsMarkupAndNormalizesAnkiFieldText() {
        assertEquals(
            "日本語 & ことば",
            cleanAnkiDroidField("<b>日本語</b><br> &amp; ことば")
        )
    }
}
