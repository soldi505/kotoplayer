package com.kotoplay.app.ui.player

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kotoplay.app.KotoPlayApp
import com.kotoplay.app.data.db.MediaHistoryEntity
import com.kotoplay.app.data.preferences.PlayerSettings
import com.kotoplay.app.data.preferences.SecondarySubMode
import com.kotoplay.app.data.repository.FullLookupResponse
import com.kotoplay.app.data.repository.TermLookupResult
import com.kotoplay.app.data.subtitle.SubtitleCue
import com.kotoplay.app.data.subtitle.SubtitleParser
import com.kotoplay.app.data.subtitle.SubtitleTrackData
import com.kotoplay.app.data.subtitle.findActiveIndex
import com.kotoplay.app.domain.japanese.SubtitleToken
import com.kotoplay.app.domain.japanese.YouTubeUrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.Charset

enum class MediaSourceType {
    LOCAL, STREAM, YOUTUBE, DEMO
}

data class MediaLaunchRequest(
    val title: String,
    val sourceUri: String,
    val sourceType: MediaSourceType,
    val primarySubUri: String? = null,
    val secondarySubUri: String? = null,
    val resumePositionMs: Long = 0L,
    val initialOffsetMs: Long = 0L
)

data class PlayerUiState(
    val title: String = "",
    val sourceUri: String = "",
    val sourceType: MediaSourceType = MediaSourceType.DEMO,
    val youtubeVideoId: String? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val primaryTrack: SubtitleTrackData? = null,
    val secondaryTrack: SubtitleTrackData? = null,
    val embeddedCueText: String = "",
    val activePrimaryIndex: Int = -1,
    val activeSecondaryText: String = "",
    val activeTokens: List<SubtitleToken> = emptyList(),
    val subtitleOffsetMs: Long = 0L,
    val autoPauseEnabled: Boolean = false,
    val loopCurrentCue: Boolean = false,
    val showFurigana: Boolean = true,
    val secondaryMode: SecondarySubMode = SecondarySubMode.BLURRED,
    val secondaryRevealedForCue: Boolean = false,
    val showControls: Boolean = true,
    val showTranscript: Boolean = false,
    val showOffsetSheet: Boolean = false,
    val lookupResponse: FullLookupResponse? = null,
    val lookupFullText: String = "",
    val selectedRange: IntRange? = null,
    val pausedByLookup: Boolean = false,
    val statusMessage: String? = null
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as KotoPlayApp
    private val dictRepo = app.dictionaryRepository
    private val historyDao = app.database.mediaHistoryDao()
    private val prefs = app.playerPreferences

    val settings: StateFlow<PlayerSettings> = prefs.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        PlayerSettings()
    )

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val tokenCache = object : LinkedHashMap<String, List<SubtitleToken>>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<SubtitleToken>>?): Boolean =
            size > 120
    }

    private var tokenizeJob: Job? = null
    private var lastAutoPausedCueIndex: Int = -1
    private var lastSavedHistoryAt: Long = 0L

    // Callback para o PlayerScreen solicitar ações ao ExoPlayer / YouTube / Demo
    var onCommandSeek: ((Long) -> Unit)? = null
    var onCommandPause: (() -> Unit)? = null
    var onCommandPlay: (() -> Unit)? = null
    var onCommandSpeed: ((Float) -> Unit)? = null

    fun openMedia(request: MediaLaunchRequest) {
        val currentSettings = settings.value
        val ytId = if (request.sourceType == MediaSourceType.YOUTUBE) {
            YouTubeUrlUtils.extractVideoId(request.sourceUri)
        } else null

        tokenCache.clear()
        lastAutoPausedCueIndex = -1

        _uiState.value = PlayerUiState(
            title = request.title,
            sourceUri = request.sourceUri,
            sourceType = request.sourceType,
            youtubeVideoId = ytId,
            positionMs = request.resumePositionMs,
            durationMs = if (request.sourceType == MediaSourceType.DEMO) 64_500L else 0L,
            playbackSpeed = currentSettings.defaultPlaybackSpeed,
            subtitleOffsetMs = request.initialOffsetMs,
            autoPauseEnabled = currentSettings.autoPausePerSubtitle,
            showFurigana = currentSettings.showFurigana,
            secondaryMode = currentSettings.secondarySubMode,
            isPlaying = request.sourceType == MediaSourceType.DEMO
        )

        viewModelScope.launch {
            if (request.sourceType == MediaSourceType.DEMO) {
                loadDemoSubtitles()
            } else {
                request.primarySubUri?.let { loadSubtitleUri(Uri.parse(it), isSecondary = false) }
                request.secondarySubUri?.let { loadSubtitleUri(Uri.parse(it), isSecondary = true) }
            }
            saveHistoryRecord(request)
        }
    }

    private suspend fun loadDemoSubtitles() = withContext(Dispatchers.IO) {
        val jpRaw = app.assets.open("demo_jp.srt").bufferedReader(Charsets.UTF_8).readText()
        val ptRaw = app.assets.open("demo_pt.srt").bufferedReader(Charsets.UTF_8).readText()
        val jpTrack = SubtitleParser.parse(jpRaw, "demo_jp.srt")
        val ptTrack = SubtitleParser.parse(ptRaw, "demo_pt.srt")
        _uiState.update { it.copy(primaryTrack = jpTrack, secondaryTrack = ptTrack) }
        onPlaybackTick(850L, 64_500L)
    }

    private suspend fun saveHistoryRecord(request: MediaLaunchRequest) {
        val existing = historyDao.findByUri(request.sourceUri)
        historyDao.upsert(
            MediaHistoryEntity(
                id = existing?.id ?: 0,
                title = request.title,
                sourceUri = request.sourceUri,
                sourceType = request.sourceType.name,
                primarySubUri = request.primarySubUri ?: existing?.primarySubUri,
                primarySubName = existing?.primarySubName,
                secondarySubUri = request.secondarySubUri ?: existing?.secondarySubUri,
                secondarySubName = existing?.secondarySubName,
                lastPositionMs = request.resumePositionMs.takeIf { it > 0 } ?: (existing?.lastPositionMs ?: 0L),
                durationMs = existing?.durationMs ?: 0L,
                subtitleOffsetMs = request.initialOffsetMs,
                lastPlayedAt = System.currentTimeMillis()
            )
        )
    }

    fun loadSubtitleUri(uri: Uri, isSecondary: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val fileName = resolveFileName(uri) ?: "legenda.srt"
                val bytes = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Não foi possível ler o arquivo de legenda.")
                val text = decodeSubtitleBytes(bytes)
                val parsed = SubtitleParser.parse(text, fileName)
                if (parsed.cues.isEmpty()) {
                    error("Nenhuma fala encontrada em $fileName")
                }

                tokenCache.clear()
                _uiState.update { state ->
                    if (isSecondary) {
                        state.copy(
                            secondaryTrack = parsed,
                            statusMessage = "Legenda secundária carregada: ${parsed.cues.size} falas"
                        )
                    } else {
                        state.copy(
                            primaryTrack = parsed,
                            activePrimaryIndex = -1,
                            statusMessage = "Legenda carregada: ${parsed.cues.size} falas (${parsed.format.name})"
                        )
                    }
                }

                // Atualiza histórico com URI da legenda
                val src = _uiState.value.sourceUri
                if (src.isNotBlank()) {
                    val existing = historyDao.findByUri(src)
                    if (existing != null) {
                        historyDao.upsert(
                            if (isSecondary) {
                                existing.copy(secondarySubUri = uri.toString(), secondarySubName = fileName)
                            } else {
                                existing.copy(primarySubUri = uri.toString(), primarySubName = fileName)
                            }
                        )
                    }
                }

                // Re-sincroniza legenda imediatamente na posição atual
                val cur = _uiState.value
                onPlaybackTick(cur.positionMs, cur.durationMs, forceRefresh = true)
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Erro na legenda: ${err.message}") }
            }
        }
    }

    fun onEmbeddedCueChanged(text: String) {
        val cleaned = text.trim()
        val state = _uiState.value
        if (state.primaryTrack != null) return // legenda externa tem prioridade
        if (cleaned == state.embeddedCueText) return
        _uiState.update { it.copy(embeddedCueText = cleaned) }
        if (cleaned.isNotEmpty()) {
            requestTokenization(cleaned)
        } else {
            _uiState.update { it.copy(activeTokens = emptyList()) }
        }
    }

    fun onPlayingChanged(playing: Boolean) {
        _uiState.update { it.copy(isPlaying = playing) }
    }

    fun onPlaybackTick(positionMs: Long, durationMs: Long, forceRefresh: Boolean = false) {
        val state = _uiState.value
        val cues = state.primaryTrack?.cues.orEmpty()
        val secCues = state.secondaryTrack?.cues.orEmpty()
        val offset = state.subtitleOffsetMs

        // Loop da frase atual
        if (state.loopCurrentCue && state.isPlaying && state.activePrimaryIndex in cues.indices) {
            val activeCue = cues[state.activePrimaryIndex]
            val endWithOffset = activeCue.endMs + offset
            if (positionMs >= endWithOffset - 40L) {
                val target = (activeCue.startMs + offset).coerceAtLeast(0L)
                onCommandSeek?.invoke(target)
                return
            }
        }

        // Auto-pause ao terminar a legenda atual
        if (state.autoPauseEnabled && state.isPlaying && state.activePrimaryIndex in cues.indices) {
            val activeCue = cues[state.activePrimaryIndex]
            val endWithOffset = activeCue.endMs + offset
            if (positionMs >= endWithOffset - 60L && lastAutoPausedCueIndex != state.activePrimaryIndex) {
                lastAutoPausedCueIndex = state.activePrimaryIndex
                onCommandPause?.invoke()
                _uiState.update { it.copy(isPlaying = false, positionMs = positionMs) }
                return
            }
        }

        val newPrimaryIdx = if (cues.isNotEmpty()) cues.findActiveIndex(positionMs, offset) else -1
        val secIdx = if (secCues.isNotEmpty()) secCues.findActiveIndex(positionMs, offset) else -1
        val newSecText = if (secIdx in secCues.indices) secCues[secIdx].text else ""

        val primaryChanged = forceRefresh || newPrimaryIdx != state.activePrimaryIndex
        _uiState.update {
            it.copy(
                positionMs = positionMs,
                durationMs = if (durationMs > 0) durationMs else it.durationMs,
                activePrimaryIndex = newPrimaryIdx,
                activeSecondaryText = newSecText,
                secondaryRevealedForCue = if (primaryChanged) false else it.secondaryRevealedForCue
            )
        }

        if (primaryChanged && cues.isNotEmpty()) {
            if (newPrimaryIdx in cues.indices) {
                if (newPrimaryIdx != lastAutoPausedCueIndex) {
                    lastAutoPausedCueIndex = -1
                }
                requestTokenization(cues[newPrimaryIdx].text)
            } else {
                _uiState.update { it.copy(activeTokens = emptyList()) }
            }
        }

        // Salva progresso periodicamente (a cada 5 segundos)
        val now = System.currentTimeMillis()
        if (now - lastSavedHistoryAt > 5000L && state.sourceUri.isNotBlank() && durationMs > 0L) {
            lastSavedHistoryAt = now
            viewModelScope.launch(Dispatchers.IO) {
                historyDao.updateProgress(state.sourceUri, positionMs, durationMs, offset, now)
            }
        }
    }

    private fun requestTokenization(text: String) {
        tokenCache[text]?.let { cached ->
            _uiState.update { it.copy(activeTokens = cached) }
            return
        }
        tokenizeJob?.cancel()
        tokenizeJob = viewModelScope.launch {
            val tokens = dictRepo.tokenizeSubtitle(text)
            tokenCache[text] = tokens
            _uiState.update { it.copy(activeTokens = tokens) }
        }
    }

    fun currentPrimarySubtitleText(): String {
        val state = _uiState.value
        val cues = state.primaryTrack?.cues
        return if (cues != null && state.activePrimaryIndex in cues.indices) {
            cues[state.activePrimaryIndex].text
        } else {
            state.embeddedCueText
        }
    }

    fun lookupToken(token: SubtitleToken) {
        if (token.isPunctuation) return
        val fullText = currentPrimarySubtitleText()
        if (fullText.isBlank()) return
        lookupAtIndex(fullText, token.startIndex, preferredLength = token.surface.length)
    }

    fun lookupAtIndex(fullText: String, startIndex: Int, preferredLength: Int? = null) {
        val state = _uiState.value
        val shouldPause = settings.value.pauseOnWordTap && state.isPlaying
        if (shouldPause) {
            onCommandPause?.invoke()
        }

        viewModelScope.launch {
            val response = dictRepo.lookupAt(fullText, startIndex, preferredLength)
            val end = (startIndex + response.matchedLength).coerceAtMost(fullText.length)
            _uiState.update {
                it.copy(
                    lookupResponse = response,
                    lookupFullText = fullText,
                    selectedRange = if (end > startIndex) startIndex until end else startIndex..startIndex,
                    pausedByLookup = it.pausedByLookup || shouldPause,
                    isPlaying = if (shouldPause) false else it.isPlaying
                )
            }

            // Registra a palavra mais relevante no histórico de consultas
            val top = response.terms.firstOrNull()
            if (top != null) {
                dictRepo.recordLookup(
                    term = top,
                    contextSentence = fullText,
                    contextTranslation = state.activeSecondaryText,
                    mediaTitle = state.title,
                    timestampMs = state.positionMs
                )
            }
        }
    }

    fun adjustLookupWindow(delta: Int) {
        val resp = _uiState.value.lookupResponse ?: return
        val fullText = _uiState.value.lookupFullText
        val maxLen = (fullText.length - resp.startIndex).coerceAtLeast(1)
        val nextLen = (resp.matchedLength + delta).coerceIn(1, minOf(12, maxLen))
        if (nextLen != resp.matchedLength) {
            lookupAtIndex(fullText, resp.startIndex, preferredLength = nextLen)
        }
    }

    fun shiftLookupStart(delta: Int) {
        val resp = _uiState.value.lookupResponse ?: return
        val fullText = _uiState.value.lookupFullText
        val nextStart = (resp.startIndex + delta).coerceIn(0, (fullText.length - 1).coerceAtLeast(0))
        if (nextStart != resp.startIndex) {
            lookupAtIndex(fullText, nextStart, preferredLength = null)
        }
    }

    fun dismissLookup() {
        val shouldResume = _uiState.value.pausedByLookup
        _uiState.update {
            it.copy(
                lookupResponse = null,
                selectedRange = null,
                pausedByLookup = false
            )
        }
        if (shouldResume) {
            onCommandPlay?.invoke()
            _uiState.update { it.copy(isPlaying = true) }
        }
    }

    fun toggleFavorite(term: TermLookupResult) {
        val state = _uiState.value
        viewModelScope.launch {
            val isFav = dictRepo.toggleFavorite(
                term = term,
                contextSentence = state.lookupFullText,
                contextTranslation = state.activeSecondaryText,
                mediaTitle = state.title,
                timestampMs = state.positionMs
            )
            _uiState.update { cur ->
                val resp = cur.lookupResponse ?: return@update cur
                val updated = resp.terms.map {
                    if (it.expression == term.expression && it.reading == term.reading) {
                        it.copy(isFavorite = isFav)
                    } else it
                }
                cur.copy(
                    lookupResponse = resp.copy(terms = updated),
                    statusMessage = if (isFav) "Salvo nos favoritos ★" else "Removido dos favoritos"
                )
            }
        }
    }

    fun jumpToCue(cue: SubtitleCue) {
        val target = (cue.startMs + _uiState.value.subtitleOffsetMs + 20L).coerceAtLeast(0L)
        lastAutoPausedCueIndex = -1
        onCommandSeek?.invoke(target)
        onPlaybackTick(target, _uiState.value.durationMs, forceRefresh = true)
    }

    fun jumpRelativeCue(delta: Int) {
        val state = _uiState.value
        val cues = state.primaryTrack?.cues ?: return
        if (cues.isEmpty()) return
        val adjusted = state.positionMs - state.subtitleOffsetMs
        val targetIndex = when {
            delta == 0 -> {
                if (state.activePrimaryIndex in cues.indices) state.activePrimaryIndex
                else cues.indexOfLast { it.startMs <= adjusted }.coerceAtLeast(0)
            }
            delta < 0 -> {
                val base = if (state.activePrimaryIndex in cues.indices) state.activePrimaryIndex
                else cues.indexOfLast { it.startMs <= adjusted } + 1
                (base + delta).coerceIn(0, cues.lastIndex)
            }
            else -> {
                val base = if (state.activePrimaryIndex in cues.indices) state.activePrimaryIndex
                else cues.indexOfFirst { it.startMs > adjusted }.let { if (it < 0) cues.lastIndex else it - 1 }
                (base + delta).coerceIn(0, cues.lastIndex)
            }
        }
        jumpToCue(cues[targetIndex])
    }

    fun adjustOffset(deltaMs: Long) {
        _uiState.update { it.copy(subtitleOffsetMs = it.subtitleOffsetMs + deltaMs) }
        val cur = _uiState.value
        onPlaybackTick(cur.positionMs, cur.durationMs, forceRefresh = true)
    }

    fun resetOffset() {
        _uiState.update { it.copy(subtitleOffsetMs = 0L) }
        val cur = _uiState.value
        onPlaybackTick(cur.positionMs, cur.durationMs, forceRefresh = true)
    }

    fun toggleAutoPause() {
        lastAutoPausedCueIndex = -1
        _uiState.update {
            val next = !it.autoPauseEnabled
            it.copy(
                autoPauseEnabled = next,
                statusMessage = if (next) "Auto-pause ativado" else "Auto-pause desativado"
            )
        }
    }

    fun toggleLoopCue() {
        _uiState.update {
            val next = !it.loopCurrentCue
            it.copy(
                loopCurrentCue = next,
                statusMessage = if (next) "Repetindo frase atual" else "Loop de frase desativado"
            )
        }
    }

    fun toggleFurigana() {
        _uiState.update { it.copy(showFurigana = !it.showFurigana) }
    }

    fun cycleSecondaryMode() {
        _uiState.update {
            val next = when (it.secondaryMode) {
                SecondarySubMode.VISIBLE -> SecondarySubMode.BLURRED
                SecondarySubMode.BLURRED -> SecondarySubMode.HIDDEN
                SecondarySubMode.HIDDEN -> SecondarySubMode.VISIBLE
            }
            val label = when (next) {
                SecondarySubMode.VISIBLE -> "Legenda 2: visível"
                SecondarySubMode.BLURRED -> "Legenda 2: oculta (toque p/ revelar)"
                SecondarySubMode.HIDDEN -> "Legenda 2: desativada"
            }
            it.copy(secondaryMode = next, statusMessage = label)
        }
    }

    fun revealSecondaryCue() {
        _uiState.update { it.copy(secondaryRevealedForCue = !it.secondaryRevealedForCue) }
    }

    fun setPlaybackSpeed(speed: Float) {
        _uiState.update { it.copy(playbackSpeed = speed) }
        onCommandSpeed?.invoke(speed)
    }

    fun toggleControls() {
        _uiState.update { it.copy(showControls = !it.showControls) }
    }

    fun setShowTranscript(show: Boolean) {
        _uiState.update { it.copy(showTranscript = show) }
    }

    fun setShowOffsetSheet(show: Boolean) {
        _uiState.update { it.copy(showOffsetSheet = show) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun resolveFileName(uri: Uri): String? {
        return runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun decodeSubtitleBytes(bytes: ByteArray): String {
        // Verifica BOM UTF-16
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, Charsets.UTF_16LE)
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, Charsets.UTF_16BE)
            }
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        // Se tiver muitos caracteres de substituição , tenta Shift_JIS (comum em legendas antigas de anime)
        val replacementCount = utf8.count { it == '\uFFFD' }
        if (replacementCount > 3 && Charset.isSupported("Shift_JIS")) {
            return String(bytes, Charset.forName("Shift_JIS"))
        }
        return utf8
    }
}
