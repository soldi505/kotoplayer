package com.kotoplay.app

import android.app.Application
import com.kotoplay.app.data.db.KotoDatabase
import com.kotoplay.app.data.preferences.PlayerPreferences
import com.kotoplay.app.data.repository.AnkiDroidRepository
import com.kotoplay.app.data.repository.AnkiRepository
import com.kotoplay.app.data.repository.DictionaryRepository
import com.kotoplay.app.data.repository.StatsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KotoPlayApp : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: KotoDatabase by lazy { KotoDatabase.getInstance(this) }
    val dictionaryRepository: DictionaryRepository by lazy { DictionaryRepository(this, database) }
    val playerPreferences: PlayerPreferences by lazy { PlayerPreferences(this) }
    val ankiRepository: AnkiRepository by lazy { AnkiRepository(this, database) }
    val ankiDroidRepository: AnkiDroidRepository by lazy { AnkiDroidRepository(database) }
    val statsRepository: StatsRepository by lazy { StatsRepository(database) }

    override fun onCreate() {
        super.onCreate()
        // Pré-carrega o dicionário Yomitan v3 de amostra na primeira abertura
        applicationScope.launch {
            runCatching { dictionaryRepository.ensureSampleDictionaryIfEmpty() }
        }
    }
}
