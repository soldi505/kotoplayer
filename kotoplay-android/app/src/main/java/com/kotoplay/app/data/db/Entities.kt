package com.kotoplay.app.data.db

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
    val lastPlayedAt: Long = System.currentTimeMillis()
)
