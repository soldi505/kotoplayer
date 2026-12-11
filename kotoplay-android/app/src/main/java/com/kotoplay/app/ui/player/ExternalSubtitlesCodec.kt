package com.kotoplay.app.ui.player

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ExternalSubHint(
    val uri: String,
    val name: String
)

/** Safe, version-tolerant persistence for external subtitle choices in playback history. */
object ExternalSubtitlesCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(ExternalSubHint.serializer())

    fun encode(hints: List<ExternalSubHint>): String = json.encodeToString(serializer, hints)

    fun decode(serialized: String?): List<ExternalSubHint> {
        if (serialized.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(serializer, serialized) }
            .getOrDefault(emptyList())
    }
}
