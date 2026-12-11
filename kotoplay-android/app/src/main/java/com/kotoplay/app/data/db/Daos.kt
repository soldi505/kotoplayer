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

    @Query("UPDATE media_history SET totalWordCount = :total, knownWordCount = :known, knownPercent = :percent WHERE sourceUri = :uri")
    suspend fun updateWordStats(uri: String, total: Int, known: Int, percent: Int)

    @Query("DELETE FROM media_history WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface DailyStatsDao {
    @Query("SELECT * FROM daily_stats ORDER BY date DESC LIMIT 365")
    fun observeRecent(): Flow<List<DailyStatsEntity>>

    @Query("SELECT * FROM daily_stats ORDER BY date DESC LIMIT 365")
    suspend fun getRecent(): List<DailyStatsEntity>

    @Query("SELECT * FROM daily_stats WHERE date = :date LIMIT 1")
    suspend fun findByDate(date: String): DailyStatsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: DailyStatsEntity)

    @Query("SELECT COALESCE(SUM(watchSeconds), 0) FROM daily_stats")
    suspend fun totalWatchSeconds(): Long

    @Query("SELECT COALESCE(SUM(wordsLookedUp), 0) FROM daily_stats")
    suspend fun totalLookups(): Int

    @Query("SELECT COALESCE(SUM(wordsSaved), 0) FROM daily_stats")
    suspend fun totalSaved(): Int

    @Query("SELECT COALESCE(SUM(videosWatched), 0) FROM daily_stats")
    suspend fun totalVideos(): Int

    @Query("SELECT COUNT(*) FROM daily_stats WHERE watchSeconds >= 30 OR wordsLookedUp > 0")
    suspend fun activeDaysCount(): Int
}

data class StateCount(val state: String, val count: Int)

@Dao
interface AnkiWordDao {
    @Query("SELECT * FROM anki_words ORDER BY expression ASC LIMIT 5000")
    fun observeAll(): Flow<List<AnkiWordEntity>>

    @Query("SELECT COUNT(*) FROM anki_words")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM anki_words")
    suspend fun count(): Int

    @Query("SELECT state, COUNT(*) as count FROM anki_words GROUP BY state")
    fun observeCountsByState(): Flow<List<StateCount>>

    @Query("SELECT state, COUNT(*) as count FROM anki_words GROUP BY state")
    suspend fun countsByState(): List<StateCount>

    @Query("SELECT * FROM anki_words WHERE expression IN (:keys) OR reading IN (:keys)")
    suspend fun findByExpressionsOrReadings(keys: List<String>): List<AnkiWordEntity>

    @Query("SELECT * FROM anki_words WHERE expression = :expression LIMIT 1")
    suspend fun findOne(expression: String): AnkiWordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<AnkiWordEntity>)

    @Query("DELETE FROM anki_words")
    suspend fun clearAll()
}
