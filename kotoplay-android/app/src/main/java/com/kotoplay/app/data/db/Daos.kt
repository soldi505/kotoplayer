package com.kotoplay.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class TermLookupLight(
    val expression: String,
    val reading: String,
    val rules: String,
    val score: Int
)

@Dao
interface DictionaryDao {
    @Query("SELECT * FROM dictionaries ORDER BY priority ASC, id ASC")
    fun observeAll(): Flow<List<DictionaryMetaEntity>>

    @Query("SELECT * FROM dictionaries ORDER BY priority ASC, id ASC")
    suspend fun getAll(): List<DictionaryMetaEntity>

    @Query("SELECT COUNT(*) FROM dictionaries")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(priority), -1) + 1 FROM dictionaries")
    suspend fun nextPriority(): Int

    @Insert
    suspend fun insert(meta: DictionaryMetaEntity): Long

    @Update
    suspend fun update(meta: DictionaryMetaEntity)

    @Query("UPDATE dictionaries SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE dictionaries SET priority = :priority WHERE id = :id")
    suspend fun setPriority(id: Long, priority: Int)

    @Query("DELETE FROM dictionaries WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface TermDao {
    @Insert
    suspend fun insertAll(entries: List<TermEntryEntity>)

    @Query(
        """
        SELECT t.* FROM terms t
        INNER JOIN dictionaries d ON t.dictionaryId = d.id
        WHERE d.enabled = 1 AND (t.expression IN (:keys) OR t.reading IN (:keys))
        ORDER BY d.priority ASC, t.score DESC
        LIMIT 80
        """
    )
    suspend fun findByKeys(keys: List<String>): List<TermEntryEntity>

    @Query(
        """
        SELECT t.expression, t.reading, t.rules, t.score FROM terms t
        INNER JOIN dictionaries d ON t.dictionaryId = d.id
        WHERE d.enabled = 1 AND (t.expression IN (:keys) OR t.reading IN (:keys))
        ORDER BY d.priority ASC, t.score DESC
        LIMIT 40
        """
    )
    suspend fun findLightByKeys(keys: List<String>): List<TermLookupLight>
}

@Dao
interface TermMetaDao {
    @Insert
    suspend fun insertAll(entries: List<TermMetaEntity>)

    @Query(
        """
        SELECT m.* FROM term_meta m
        INNER JOIN dictionaries d ON m.dictionaryId = d.id
        WHERE d.enabled = 1 AND m.expression IN (:expressions)
        ORDER BY d.priority ASC
        """
    )
    suspend fun findByExpressions(expressions: List<String>): List<TermMetaEntity>
}

@Dao
interface KanjiDao {
    @Insert
    suspend fun insertAll(entries: List<KanjiEntryEntity>)

    @Query(
        """
        SELECT k.* FROM kanji k
        INNER JOIN dictionaries d ON k.dictionaryId = d.id
        WHERE d.enabled = 1 AND k.character IN (:chars)
        ORDER BY d.priority ASC
        """
    )
    suspend fun findByCharacters(chars: List<String>): List<KanjiEntryEntity>
}

@Dao
interface SavedWordDao {
    @Query("SELECT * FROM saved_words ORDER BY lookedUpAt DESC LIMIT 500")
    fun observeAll(): Flow<List<SavedWordEntity>>

    @Query("SELECT * FROM saved_words WHERE isFavorite = 1 ORDER BY lookedUpAt DESC")
    fun observeFavorites(): Flow<List<SavedWordEntity>>

    @Query("SELECT * FROM saved_words WHERE expression = :expression AND reading = :reading LIMIT 1")
    suspend fun findOne(expression: String, reading: String): SavedWordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SavedWordEntity): Long

    @Query("UPDATE saved_words SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM saved_words WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM saved_words WHERE isFavorite = 0")
    suspend fun clearNonFavorites()
}

@Dao
interface MediaHistoryDao {
    @Query("SELECT * FROM media_history ORDER BY lastPlayedAt DESC LIMIT 30")
    fun observeRecent(): Flow<List<MediaHistoryEntity>>

    @Query("SELECT * FROM media_history WHERE sourceUri = :uri LIMIT 1")
    suspend fun findByUri(uri: String): MediaHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: MediaHistoryEntity): Long

    @Query("UPDATE media_history SET lastPositionMs = :posMs, durationMs = :durMs, subtitleOffsetMs = :offsetMs, lastPlayedAt = :now WHERE sourceUri = :uri")
    suspend fun updateProgress(uri: String, posMs: Long, durMs: Long, offsetMs: Long, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM media_history WHERE id = :id")
    suspend fun deleteById(id: Long)
}
