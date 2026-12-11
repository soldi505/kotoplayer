package com.kotoplay.app.data.subtitle

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

/** Maximum size accepted for an external subtitle to keep network/local reads bounded. */
internal const val MAX_SUBTITLE_BYTES = 8 * 1024 * 1024
private const val STREAM_BUFFER_SIZE = 8 * 1024

/**
 * Reads at most [maxBytes] from an input stream. The extra byte is detected without
 * buffering the rest of an oversized file, so a large remote response cannot exhaust
 * the app's heap before it is rejected.
 */
internal class SubtitleSizeLimitExceededException(maxBytes: Int) : IOException(
    "A legenda excede o limite permitido de ${formatSizeLimit(maxBytes)}."
)

@Throws(IOException::class)
internal fun InputStream.readLimitedSubtitleBytes(
    maxBytes: Int = MAX_SUBTITLE_BYTES
): ByteArray {
    require(maxBytes > 0) { "maxBytes must be positive" }

    val output = ByteArrayOutputStream(minOf(maxBytes, STREAM_BUFFER_SIZE))
    val buffer = ByteArray(STREAM_BUFFER_SIZE)
    var totalBytes = 0

    while (true) {
        val count = read(buffer)
        when {
            count < 0 -> break
            count == 0 -> {
                // InputStream implementations should normally make progress for a non-empty
                // buffer. Fall back to a one-byte read to avoid spinning if one does not.
                val nextByte = read()
                if (nextByte < 0) break
                if (totalBytes >= maxBytes) throw SubtitleSizeLimitExceededException(maxBytes)
                output.write(nextByte)
                totalBytes++
            }
            else -> {
                if (count > maxBytes - totalBytes) throw SubtitleSizeLimitExceededException(maxBytes)
                output.write(buffer, 0, count)
                totalBytes += count
            }
        }
    }

    return output.toByteArray()
}

private fun formatSizeLimit(maxBytes: Int): String {
    val bytesPerMiB = 1024 * 1024
    return if (maxBytes % bytesPerMiB == 0) {
        "${maxBytes / bytesPerMiB} MiB"
    } else {
        "$maxBytes bytes"
    }
}
