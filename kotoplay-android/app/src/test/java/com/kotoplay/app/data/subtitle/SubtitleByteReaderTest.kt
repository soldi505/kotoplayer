package com.kotoplay.app.data.subtitle

import java.io.ByteArrayInputStream
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SubtitleByteReaderTest {

    @Test
    fun readsAStreamWithinTheLimit() {
        val expected = byteArrayOf(1, 2, 3, 4)

        val actual = ByteArrayInputStream(expected).readLimitedSubtitleBytes(maxBytes = expected.size)

        assertArrayEquals(expected, actual)
    }

    @Test
    fun rejectsAnOversizedStreamWithoutBufferingTheWholeFile() {
        val input = ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5))

        assertThrows(IOException::class.java) {
            input.readLimitedSubtitleBytes(maxBytes = 4)
        }
    }
}
