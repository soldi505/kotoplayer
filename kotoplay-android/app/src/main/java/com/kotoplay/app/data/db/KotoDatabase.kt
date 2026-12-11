package com.kotoplay.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DictionaryMetaEntity::class,
        TermEntryEntity::class,
        TermMetaEntity::class,
        KanjiEntryEntity::class,
        SavedWordEntity::class,
        MediaHistoryEntity::class,
        DailyStatsEntity::class,
        AnkiWordEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class KotoDatabase : RoomDatabase() {
    abstract fun dictionaryDao(): DictionaryDao
    abstract fun termDao(): TermDao
    abstract fun termMetaDao(): TermMetaDao
    abstract fun kanjiDao(): KanjiDao
    abstract fun savedWordDao(): SavedWordDao
    abstract fun mediaHistoryDao(): MediaHistoryDao
    abstract fun dailyStatsDao(): DailyStatsDao
    abstract fun ankiWordDao(): AnkiWordDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE media_history ADD COLUMN totalWordCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE media_history ADD COLUMN knownWordCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE media_history ADD COLUMN knownPercent INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS daily_stats (date TEXT NOT NULL PRIMARY KEY, watchSeconds INTEGER NOT NULL, wordsLookedUp INTEGER NOT NULL, wordsSaved INTEGER NOT NULL, videosWatched INTEGER NOT NULL, lastActiveAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS anki_words (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, expression TEXT NOT NULL, reading TEXT NOT NULL, state TEXT NOT NULL, intervalDays INTEGER NOT NULL, reps INTEGER NOT NULL, lapses INTEGER NOT NULL, deckName TEXT NOT NULL, importedAt INTEGER NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_anki_words_expression ON anki_words (expression)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_anki_words_state ON anki_words (state)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_anki_words_reading ON anki_words (reading)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE media_history ADD COLUMN externalSubtitleChoicesJson TEXT NOT NULL DEFAULT '[]'")
            }
        }

        @Volatile
        private var INSTANCE: KotoDatabase? = null

        fun getInstance(context: Context): KotoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KotoDatabase::class.java,
                    "kotoplay.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
