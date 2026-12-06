package com.kotoplay.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DictionaryMetaEntity::class,
        TermEntryEntity::class,
        TermMetaEntity::class,
        KanjiEntryEntity::class,
        SavedWordEntity::class,
        MediaHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class KotoDatabase : RoomDatabase() {
    abstract fun dictionaryDao(): DictionaryDao
    abstract fun termDao(): TermDao
    abstract fun termMetaDao(): TermMetaDao
    abstract fun kanjiDao(): KanjiDao
    abstract fun savedWordDao(): SavedWordDao
    abstract fun mediaHistoryDao(): MediaHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: KotoDatabase? = null

        fun getInstance(context: Context): KotoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KotoDatabase::class.java,
                    "kotoplay.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
