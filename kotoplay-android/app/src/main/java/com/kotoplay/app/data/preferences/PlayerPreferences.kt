package com.kotoplay.app.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "kotoplay_prefs")

enum class SecondarySubMode {
    VISIBLE, BLURRED, HIDDEN
}

enum class SubtitleOutlineMode(val label: String) {
    NONE("Nenhum"),
    SOFT("Suave"),
    STRONG("Forte")
}

enum class SubtitleAlign(val label: String) {
    LEFT("Esquerda"),
    CENTER("Centro"),
    RIGHT("Direita")
}

data class PlayerSettings(
    // Customização de legendas
    val subtitleFontSizeSp: Float = 24f,
    val secondaryFontSizeSp: Float = 15f,
    val furiganaScale: Float = 0.42f,
    val showFurigana: Boolean = true,
    val showSubtitleBackground: Boolean = true,
    val subtitleBgOpacity: Float = 0.72f,
    val subtitleBgColorHex: Long = 0xFF0A0C12L,
    val subtitleTextColorHex: Long = 0xFFF2F4F8L,
    val furiganaColorHex: Long = 0xFFB8C0D0L,
    val secondaryTextColorHex: Long = 0xFFD6DCE8L,
    val subtitleBold: Boolean = false,
    val subtitleOutlineMode: SubtitleOutlineMode = SubtitleOutlineMode.SOFT,
    val subtitleShadow: Boolean = true,
    val subtitleBottomMarginDp: Float = 16f,
    val subtitleCornerRadiusDp: Float = 14f,
    val subtitleAlign: SubtitleAlign = SubtitleAlign.CENTER,
    val secondarySubMode: SecondarySubMode = SecondarySubMode.BLURRED,

    // Imersão e dicionário
    val autoPausePerSubtitle: Boolean = false,
    val pauseOnWordTap: Boolean = true,
    val defaultPlaybackSpeed: Float = 1.0f,
    val highlightKnownWords: Boolean = true,
    val speakOnLookup: Boolean = false,

    // Anki + Estatísticas
    val useAnkiKnowledge: Boolean = true,
    val showEpisodeWordStats: Boolean = true,
    val trackStudyStats: Boolean = true,

    // Opções do reprodutor & gestos (todas desligáveis)
    val startInLandscape: Boolean = true,
    val immersiveFullscreen: Boolean = true,
    val keepScreenOn: Boolean = true,
    val doubleTapSeekEnabled: Boolean = true,
    val doubleTapSeekSeconds: Int = 10,
    val verticalGesturesEnabled: Boolean = true,
    val showCenterSeekButtons: Boolean = true,
    val autoHideControls: Boolean = true,
    val subtitlesFollowControls: Boolean = false,
    val preferJapaneseAudio: Boolean = true,
    val pauseOnAudioNoisy: Boolean = true
)

class PlayerPreferences(private val context: Context) {

    private object Keys {
        val FONT_SIZE = floatPreferencesKey("subtitle_font_size")
        val SEC_FONT_SIZE = floatPreferencesKey("secondary_font_size")
        val FURIGANA_SCALE = floatPreferencesKey("furigana_scale")
        val SHOW_FURIGANA = booleanPreferencesKey("show_furigana")
        val SHOW_SUB_BG = booleanPreferencesKey("show_subtitle_bg")
        val BG_OPACITY = floatPreferencesKey("subtitle_bg_opacity")
        val BG_COLOR = longPreferencesKey("subtitle_bg_color")
        val TEXT_COLOR = longPreferencesKey("subtitle_text_color")
        val FURIGANA_COLOR = longPreferencesKey("furigana_color")
        val SEC_TEXT_COLOR = longPreferencesKey("secondary_text_color")
        val SUB_BOLD = booleanPreferencesKey("subtitle_bold")
        val SUB_OUTLINE = intPreferencesKey("subtitle_outline_mode")
        val SUB_SHADOW = booleanPreferencesKey("subtitle_shadow")
        val SUB_BOTTOM_MARGIN = floatPreferencesKey("subtitle_bottom_margin_dp")
        val SUB_CORNER_RADIUS = floatPreferencesKey("subtitle_corner_radius_dp")
        val SUB_ALIGN = intPreferencesKey("subtitle_align")
        val AUTO_PAUSE = booleanPreferencesKey("auto_pause")
        val PAUSE_ON_TAP = booleanPreferencesKey("pause_on_word_tap")
        val SEC_MODE = intPreferencesKey("secondary_sub_mode")
        val SPEED = floatPreferencesKey("default_speed")
        val HIGHLIGHT = booleanPreferencesKey("highlight_known")
        val SPEAK_ON_LOOKUP = booleanPreferencesKey("speak_on_lookup")
        val USE_ANKI = booleanPreferencesKey("use_anki_knowledge")
        val SHOW_EP_STATS = booleanPreferencesKey("show_episode_word_stats")
        val TRACK_STATS = booleanPreferencesKey("track_study_stats")

        val START_LANDSCAPE = booleanPreferencesKey("start_in_landscape")
        val IMMERSIVE_FS = booleanPreferencesKey("immersive_fullscreen")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val DOUBLE_TAP_SEEK = booleanPreferencesKey("double_tap_seek_enabled")
        val DOUBLE_TAP_SEC = intPreferencesKey("double_tap_seek_seconds")
        val VERTICAL_GESTURES = booleanPreferencesKey("vertical_gestures_enabled")
        val CENTER_SEEK_BTNS = booleanPreferencesKey("show_center_seek_buttons")
        val AUTO_HIDE_CTRL = booleanPreferencesKey("auto_hide_controls")
        val SUBTITLES_FOLLOW_CTRL = booleanPreferencesKey("subtitles_follow_controls")
        val PREFER_JAPANESE_AUDIO = booleanPreferencesKey("prefer_japanese_audio")
        val PAUSE_AUDIO_NOISY = booleanPreferencesKey("pause_on_audio_noisy")
    }

    private fun readSettings(prefs: Preferences): PlayerSettings {
        val modeOrdinal = prefs[Keys.SEC_MODE] ?: SecondarySubMode.BLURRED.ordinal
        val outlineOrdinal = prefs[Keys.SUB_OUTLINE] ?: SubtitleOutlineMode.SOFT.ordinal
        val alignOrdinal = prefs[Keys.SUB_ALIGN] ?: SubtitleAlign.CENTER.ordinal
        return PlayerSettings(
            subtitleFontSizeSp = prefs[Keys.FONT_SIZE] ?: 24f,
            secondaryFontSizeSp = prefs[Keys.SEC_FONT_SIZE] ?: 15f,
            furiganaScale = prefs[Keys.FURIGANA_SCALE] ?: 0.42f,
            showFurigana = prefs[Keys.SHOW_FURIGANA] ?: true,
            showSubtitleBackground = prefs[Keys.SHOW_SUB_BG] ?: true,
            subtitleBgOpacity = prefs[Keys.BG_OPACITY] ?: 0.72f,
            subtitleBgColorHex = prefs[Keys.BG_COLOR] ?: 0xFF0A0C12L,
            subtitleTextColorHex = prefs[Keys.TEXT_COLOR] ?: 0xFFF2F4F8L,
            furiganaColorHex = prefs[Keys.FURIGANA_COLOR] ?: 0xFFB8C0D0L,
            secondaryTextColorHex = prefs[Keys.SEC_TEXT_COLOR] ?: 0xFFD6DCE8L,
            subtitleBold = prefs[Keys.SUB_BOLD] ?: false,
            subtitleOutlineMode = SubtitleOutlineMode.entries.getOrElse(outlineOrdinal) { SubtitleOutlineMode.SOFT },
            subtitleShadow = prefs[Keys.SUB_SHADOW] ?: true,
            subtitleBottomMarginDp = prefs[Keys.SUB_BOTTOM_MARGIN] ?: 16f,
            subtitleCornerRadiusDp = prefs[Keys.SUB_CORNER_RADIUS] ?: 14f,
            subtitleAlign = SubtitleAlign.entries.getOrElse(alignOrdinal) { SubtitleAlign.CENTER },
            secondarySubMode = SecondarySubMode.entries.getOrElse(modeOrdinal) { SecondarySubMode.BLURRED },
            autoPausePerSubtitle = prefs[Keys.AUTO_PAUSE] ?: false,
            pauseOnWordTap = prefs[Keys.PAUSE_ON_TAP] ?: true,
            defaultPlaybackSpeed = prefs[Keys.SPEED] ?: 1.0f,
            highlightKnownWords = prefs[Keys.HIGHLIGHT] ?: true,
            speakOnLookup = prefs[Keys.SPEAK_ON_LOOKUP] ?: false,
            useAnkiKnowledge = prefs[Keys.USE_ANKI] ?: true,
            showEpisodeWordStats = prefs[Keys.SHOW_EP_STATS] ?: true,
            trackStudyStats = prefs[Keys.TRACK_STATS] ?: true,
            startInLandscape = prefs[Keys.START_LANDSCAPE] ?: true,
            immersiveFullscreen = prefs[Keys.IMMERSIVE_FS] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            doubleTapSeekEnabled = prefs[Keys.DOUBLE_TAP_SEEK] ?: true,
            doubleTapSeekSeconds = (prefs[Keys.DOUBLE_TAP_SEC] ?: 10).coerceIn(3, 60),
            verticalGesturesEnabled = prefs[Keys.VERTICAL_GESTURES] ?: true,
            showCenterSeekButtons = prefs[Keys.CENTER_SEEK_BTNS] ?: true,
            autoHideControls = prefs[Keys.AUTO_HIDE_CTRL] ?: true,
            subtitlesFollowControls = prefs[Keys.SUBTITLES_FOLLOW_CTRL] ?: false,
            preferJapaneseAudio = prefs[Keys.PREFER_JAPANESE_AUDIO] ?: true,
            pauseOnAudioNoisy = prefs[Keys.PAUSE_AUDIO_NOISY] ?: true
        )
    }

    val settingsFlow: Flow<PlayerSettings> = context.dataStore.data.map(::readSettings)

    suspend fun update(transform: (PlayerSettings) -> PlayerSettings) {
        context.dataStore.edit { prefs ->
            val next = transform(readSettings(prefs))
            prefs[Keys.FONT_SIZE] = next.subtitleFontSizeSp
            prefs[Keys.SEC_FONT_SIZE] = next.secondaryFontSizeSp
            prefs[Keys.FURIGANA_SCALE] = next.furiganaScale
            prefs[Keys.SHOW_FURIGANA] = next.showFurigana
            prefs[Keys.SHOW_SUB_BG] = next.showSubtitleBackground
            prefs[Keys.BG_OPACITY] = next.subtitleBgOpacity
            prefs[Keys.BG_COLOR] = next.subtitleBgColorHex
            prefs[Keys.TEXT_COLOR] = next.subtitleTextColorHex
            prefs[Keys.FURIGANA_COLOR] = next.furiganaColorHex
            prefs[Keys.SEC_TEXT_COLOR] = next.secondaryTextColorHex
            prefs[Keys.SUB_BOLD] = next.subtitleBold
            prefs[Keys.SUB_OUTLINE] = next.subtitleOutlineMode.ordinal
            prefs[Keys.SUB_SHADOW] = next.subtitleShadow
            prefs[Keys.SUB_BOTTOM_MARGIN] = next.subtitleBottomMarginDp
            prefs[Keys.SUB_CORNER_RADIUS] = next.subtitleCornerRadiusDp
            prefs[Keys.SUB_ALIGN] = next.subtitleAlign.ordinal
            prefs[Keys.AUTO_PAUSE] = next.autoPausePerSubtitle
            prefs[Keys.PAUSE_ON_TAP] = next.pauseOnWordTap
            prefs[Keys.SEC_MODE] = next.secondarySubMode.ordinal
            prefs[Keys.SPEED] = next.defaultPlaybackSpeed
            prefs[Keys.HIGHLIGHT] = next.highlightKnownWords
            prefs[Keys.SPEAK_ON_LOOKUP] = next.speakOnLookup
            prefs[Keys.USE_ANKI] = next.useAnkiKnowledge
            prefs[Keys.SHOW_EP_STATS] = next.showEpisodeWordStats
            prefs[Keys.TRACK_STATS] = next.trackStudyStats
            prefs[Keys.START_LANDSCAPE] = next.startInLandscape
            prefs[Keys.IMMERSIVE_FS] = next.immersiveFullscreen
            prefs[Keys.KEEP_SCREEN_ON] = next.keepScreenOn
            prefs[Keys.DOUBLE_TAP_SEEK] = next.doubleTapSeekEnabled
            prefs[Keys.DOUBLE_TAP_SEC] = next.doubleTapSeekSeconds
            prefs[Keys.VERTICAL_GESTURES] = next.verticalGesturesEnabled
            prefs[Keys.CENTER_SEEK_BTNS] = next.showCenterSeekButtons
            prefs[Keys.AUTO_HIDE_CTRL] = next.autoHideControls
            prefs[Keys.SUBTITLES_FOLLOW_CTRL] = next.subtitlesFollowControls
            prefs[Keys.PREFER_JAPANESE_AUDIO] = next.preferJapaneseAudio
            prefs[Keys.PAUSE_AUDIO_NOISY] = next.pauseOnAudioNoisy
        }
    }
}
