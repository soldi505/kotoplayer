package com.kotoplay.app

import com.kotoplay.app.domain.japanese.EpisodeWordStats
import org.junit.Assert.assertEquals
import org.junit.Test

class EpisodeWordStatsTest {
    @Test
    fun knownAndUnknownWordsIncludeCardsNotYetLearned() {
        val stats = EpisodeWordStats(
            total = 5,
            mature = 1,
            young = 1,
            learning = 1,
            newWords = 1,
            unknown = 1
        )

        assertEquals(2, stats.known)
        assertEquals(3, stats.notKnown)
        assertEquals(40, stats.knownPercent)
    }

    @Test
    fun emptyEpisodeHasZeroPercent() {
        assertEquals(0, EpisodeWordStats().knownPercent)
    }
}
