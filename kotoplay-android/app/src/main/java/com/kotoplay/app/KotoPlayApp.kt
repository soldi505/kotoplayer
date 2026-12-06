package com.kotoplay.app

import android.app.Application
import com.kotoplay.app.data.db.KotoDatabase
import com.kotoplay.app.data.preferences.PlayerPreferences
import com.kotoplay.app.data.repository.DictionaryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KotoPlayApp : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: KotoDatabase by lazy { KotoDatabase.getInstance(this) }
    val dictionaryRepository: DictionaryRepository by lazy { DictionaryRepository(this, database) }
    val playerPreferences: PlayerPreferences by lazy { PlayerPreferences(this) }

    override fun onCreate() {
        super.onCreate()
        // Pré-carrega o dicionário Yomitan v3 de amostra na primeira abertura
        applicationScope.launch {
            runCatching { dictionaryRepository.ensureSampleDictionaryIfEmpty() }
        }
    }
}
