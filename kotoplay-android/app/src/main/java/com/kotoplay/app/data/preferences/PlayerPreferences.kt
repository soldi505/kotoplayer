package com.kotoplay.app.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "kotoplay_prefs")

enum class SecondarySubMode {
    VISIBLE, BLURRED, HIDDEN
}

data class PlayerSettings(
    val subtitleFontSizeSp: Float = 24f,
    val secondaryFontSizeSp: Float = 15f,
    val showFurigana: Boolean = true,
    val subtitleBgOpacity: Float = 0.72f,
    val autoPausePerSubtitle: Boolean = false,
    val pauseOnWordTap: Boolean = true,
    val secondarySubMode: SecondarySubMode = SecondarySubMode.BLURRED,
    val defaultPlaybackSpeed: Float = 1.0f,
    val highlightKnownWords: Boolean = true,
    val speakOnLookup: Boolean = false
)

class PlayerPreferences(private val context: Context) {

    private object Keys {
        val FONT_SIZE = floatPreferencesKey("subtitle_font_size")
        val SEC_FONT_SIZE = floatPreferencesKey("secondary_font_size")
        val SHOW_FURIGANA = booleanPreferencesKey("show_furigana")
        val BG_OPACITY = floatPreferencesKey("subtitle_bg_opacity")
        val AUTO_PAUSE = booleanPreferencesKey("auto_pause")
        val PAUSE_ON_TAP = booleanPreferencesKey("pause_on_word_tap")
        val SEC_MODE = intPreferencesKey("secondary_sub_mode")
        val SPEED = floatPreferencesKey("default_speed")
        val HIGHLIGHT = booleanPreferencesKey("highlight_known")
        val SPEAK_ON_LOOKUP = booleanPreferencesKey("speak_on_lookup")
    }

    val settingsFlow: Flow<PlayerSettings> = context.dataStore.data.map { prefs ->
        val modeOrdinal = prefs[Keys.SEC_MODE] ?: SecondarySubMode.BLURRED.ordinal
        PlayerSettings(
            subtitleFontSizeSp = prefs[Keys.FONT_SIZE] ?: 24f,
            secondaryFontSizeSp = prefs[Keys.SEC_FONT_SIZE] ?: 15f,
            showFurigana = prefs[Keys.SHOW_FURIGANA] ?: true,
            subtitleBgOpacity = prefs[Keys.BG_OPACITY] ?: 0.72f,
            autoPausePerSubtitle = prefs[Keys.AUTO_PAUSE] ?: false,
            pauseOnWordTap = prefs[Keys.PAUSE_ON_TAP] ?: true,
            secondarySubMode = SecondarySubMode.entries.getOrElse(modeOrdinal) { SecondarySubMode.BLURRED },
            defaultPlaybackSpeed = prefs[Keys.SPEED] ?: 1.0f,
            highlightKnownWords = prefs[Keys.HIGHLIGHT] ?: true,
            speakOnLookup = prefs[Keys.SPEAK_ON_LOOKUP] ?: false
        )
    }

    suspend fun update(transform: (PlayerSettings) -> PlayerSettings) {
        context.dataStore.edit { prefs ->
            val modeOrdinal = prefs[Keys.SEC_MODE] ?: SecondarySubMode.BLURRED.ordinal
            val current = PlayerSettings(
                subtitleFontSizeSp = prefs[Keys.FONT_SIZE] ?: 24f,
                secondaryFontSizeSp = prefs[Keys.SEC_FONT_SIZE] ?: 15f,
                showFurigana = prefs[Keys.SHOW_FURIGANA] ?: true,
                subtitleBgOpacity = prefs[Keys.BG_OPACITY] ?: 0.72f,
                autoPausePerSubtitle = prefs[Keys.AUTO_PAUSE] ?: false,
                pauseOnWordTap = prefs[Keys.PAUSE_ON_TAP] ?: true,
                secondarySubMode = SecondarySubMode.entries.getOrElse(modeOrdinal) { SecondarySubMode.BLURRED },
                defaultPlaybackSpeed = prefs[Keys.SPEED] ?: 1.0f,
                highlightKnownWords = prefs[Keys.HIGHLIGHT] ?: true,
                speakOnLookup = prefs[Keys.SPEAK_ON_LOOKUP] ?: false
            )
            val next = transform(current)
            prefs[Keys.FONT_SIZE] = next.subtitleFontSizeSp
            prefs[Keys.SEC_FONT_SIZE] = next.secondaryFontSizeSp
            prefs[Keys.SHOW_FURIGANA] = next.showFurigana
            prefs[Keys.BG_OPACITY] = next.subtitleBgOpacity
            prefs[Keys.AUTO_PAUSE] = next.autoPausePerSubtitle
            prefs[Keys.PAUSE_ON_TAP] = next.pauseOnWordTap
            prefs[Keys.SEC_MODE] = next.secondarySubMode.ordinal
            prefs[Keys.SPEED] = next.defaultPlaybackSpeed
            prefs[Keys.HIGHLIGHT] = next.highlightKnownWords
            prefs[Keys.SPEAK_ON_LOOKUP] = next.speakOnLookup
        }
    }
}
