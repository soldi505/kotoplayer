package com.kotoplay.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "dictionaries")
data class DictionaryMetaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val revision: String,
    val formatVersion: Int,
    val author: String = "",
    val description: String = "",
    val termCount: Int = 0,
    val metaCount: Int = 0,
    val kanjiCount: Int = 0,
    val priority: Int = 0,
    val enabled: Boolean = true,
    val importedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "terms",
    foreignKeys = [
        ForeignKey(
            entity = DictionaryMetaEntity::class,
            parentColumns = ["id"],
            childColumns = ["dictionaryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("dictionaryId"),
        Index("expression"),
        Index("reading")
    ]
)
data class TermEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dictionaryId: Long,
    val expression: String,
    val reading: String,
    val definitionTags: String,
    val rules: String,
    val score: Int,
    val glossaryJson: String, // JSON array de strings legíveis
    val sequence: Long,
    val termTags: String
)

@Entity(
    tableName = "term_meta",
    foreignKeys = [
        ForeignKey(
            entity = DictionaryMetaEntity::class,
            parentColumns = ["id"],
            childColumns = ["dictionaryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("dictionaryId"),
        Index("expression")
    ]
)
data class TermMetaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dictionaryId: Long,
    val expression: String,
    val reading: String,
    val mode: String, // "pitch" ou "freq"
    val pitchPositions: String = "", // ex: "0,1"
    val freqValue: Int = Int.MAX_VALUE,
    val freqDisplay: String = ""
)

@Entity(
    tableName = "kanji",
    foreignKeys = [
        ForeignKey(
            entity = DictionaryMetaEntity::class,
            parentColumns = ["id"],
            childColumns = ["dictionaryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("dictionaryId"),
        Index("character")
    ]
)
data class KanjiEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dictionaryId: Long,
    val character: String,
    val onyomi: String,
    val kunyomi: String,
    val tags: String,
    val meaningsJson: String,
    val strokes: String = "",
    val jlpt: String = "",
    val grade: String = ""
)

@Entity(
    tableName = "saved_words",
    indices = [Index("expression"), Index("isFavorite")]
)
data class SavedWordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val expression: String,
    val reading: String,
    val surfaceForm: String,
    val meaningSummary: String,
    val pitchLabel: String = "",
    val contextSentence: String = "",
    val contextTranslation: String = "",
    val mediaTitle: String = "",
    val timestampMs: Long = 0L,
    val isFavorite: Boolean = false,
    val lookedUpAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "media_history",
    indices = [Index(value = ["sourceUri"], unique = true)]
)
data class MediaHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sourceUri: String,
    val sourceType: String, // "LOCAL", "STREAM", "YOUTUBE", "DEMO"
    val primarySubUri: String? = null,
    val primarySubName: String? = null,
    val secondarySubUri: String? = null,
    val secondarySubName: String? = null,
    val lastPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val subtitleOffsetMs: Long = 0L,
    val lastPlayedAt: Long = System.currentTimeMillis(),
    // Estatísticas de conhecimento do episódio (Anki)
    @ColumnInfo(defaultValue = "0") val totalWordCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val knownWordCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val knownPercent: Int = 0,
    @ColumnInfo(defaultValue = "'[]'") val externalSubtitleChoicesJson: String = "[]"
)

/**
 * Estatísticas diárias de estudo (streak + tempo de imersão).
 * Uma linha por dia (date = "yyyy-MM-dd").
 */
@Entity(tableName = "daily_stats")
data class DailyStatsEntity(
    @PrimaryKey val date: String,
    val watchSeconds: Long = 0L,
    val wordsLookedUp: Int = 0,
    val wordsSaved: Int = 0,
    val videosWatched: Int = 0,
    val lastActiveAt: Long = System.currentTimeMillis()
)

/**
 * Conhecimento de uma palavra vindo do Anki (importado via .apkg/.anki2/CSV/JSON
 * ou sincronizado do AnkiDroid). Usado para colorir a legenda e calcular
 * a % de palavras conhecidas por episódio.
 *
 * state: "NEW" | "LEARNING" | "YOUNG" | "MATURE" | "SUSPENDED"
 * - NEW: no Anki, nunca estudada
 * - LEARNING: em aprendizado (type 1/3)
 * - YOUNG: review com intervalo < 21 dias
 * - MATURE: review com intervalo >= 21 dias
 */
@Entity(
    tableName = "anki_words",
    indices = [
        Index(value = ["expression"], unique = true),
        Index("reading"),
        Index("state")
    ]
)
data class AnkiWordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val expression: String,
    val reading: String = "",
    val state: String = "NEW",
    val intervalDays: Int = 0,
    val reps: Int = 0,
    val lapses: Int = 0,
    val deckName: String = "",
    val importedAt: Long = System.currentTimeMillis()
)
