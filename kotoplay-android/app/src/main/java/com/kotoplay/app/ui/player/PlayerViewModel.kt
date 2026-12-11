package com.kotoplay.app.ui.player

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kotoplay.app.KotoPlayApp
import com.kotoplay.app.data.db.MediaHistoryEntity
import com.kotoplay.app.data.preferences.PlayerSettings
import com.kotoplay.app.data.preferences.SecondarySubMode
import com.kotoplay.app.data.preferences.SubtitleOutlineMode
import com.kotoplay.app.data.repository.FullLookupResponse
import com.kotoplay.app.data.repository.TermLookupResult
import com.kotoplay.app.data.subtitle.MAX_SUBTITLE_BYTES
import com.kotoplay.app.data.subtitle.SubtitleCue
import com.kotoplay.app.data.subtitle.SubtitleParser
import com.kotoplay.app.data.subtitle.SubtitleSizeLimitExceededException
import com.kotoplay.app.data.subtitle.SubtitleTrackData
import com.kotoplay.app.data.subtitle.findActiveIndex
import com.kotoplay.app.data.subtitle.readLimitedSubtitleBytes
import com.kotoplay.app.domain.japanese.AnkiState
import com.kotoplay.app.domain.japanese.EpisodeWordStats
import com.kotoplay.app.domain.japanese.KanaUtils
import com.kotoplay.app.domain.japanese.SubtitleToken
import com.kotoplay.app.domain.japanese.YouTubeUrlUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.security.MessageDigest

enum class MediaSourceType {
    LOCAL, STREAM, YOUTUBE, DEMO
}

enum class VideoResizeMode(val label: String) {
    FIT("Ajustar"),
    ZOOM("Preencher"),
    FILL("Esticar")
}

data class EmbeddedTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val details: String,
    val isSelected: Boolean,
    val isSupported: Boolean,
    val isImageSubtitle: Boolean = false
)

data class MediaLaunchRequest(
    val title: String,
    val sourceUri: String,
    val sourceType: MediaSourceType,
    val primarySubUri: String? = null,
    val secondarySubUri: String? = null,
    val primarySubName: String? = null,
    val secondarySubName: String? = null,
    val resumePositionMs: Long = 0L,
    val initialOffsetMs: Long = 0L,
    val externalSubtitleChoices: List<ExternalSubHint> = emptyList(),
    val customHeaders: Map<String, String> = emptyMap(),
    val returnResult: Boolean = false
)

data class PlayerUiState(
    val title: String = "",
    val sourceUri: String = "",
    val sourceType: MediaSourceType = MediaSourceType.DEMO,
    val youtubeVideoId: String? = null,
    val youtubeError: String? = null,
    val isPlaying: Boolean = false,
    val isMuted: Boolean = false,
    val isLocked: Boolean = false,
    val resizeMode: VideoResizeMode = VideoResizeMode.FIT,
    val showRemainingTime: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val audioTracks: List<EmbeddedTrackOption> = emptyList(),
    val embeddedSubTracks: List<EmbeddedTrackOption> = emptyList(),
    val externalSubChoices: List<ExternalSubHint> = emptyList(),
    val activeExternalSubUri: String? = null,
    val primaryTrack: SubtitleTrackData? = null,
    val secondaryTrack: SubtitleTrackData? = null,
    val useEmbeddedPrimarySub: Boolean = false,
    val primarySubDisabled: Boolean = false,
    val hasBitmapEmbeddedCue: Boolean = false,
    val embeddedCueText: String = "",
    val activePrimaryIndex: Int = -1,
    val activeSecondaryText: String = "",
    val activeTokens: List<SubtitleToken> = emptyList(),
    val activeTokensText: String = "",
    val subtitleOffsetMs: Long = 0L,
    val autoPauseEnabled: Boolean = false,
    val loopCurrentCue: Boolean = false,
    val showFurigana: Boolean = true,
    val secondaryMode: SecondarySubMode = SecondarySubMode.BLURRED,
    val secondaryRevealedForCue: Boolean = false,
    val showControls: Boolean = true,
    val showTranscript: Boolean = false,
    val showOffsetSheet: Boolean = false,
    val showTrackDialog: Boolean = false,
    val lookupResponse: FullLookupResponse? = null,
    val lookupFullText: String = "",
    val selectedRange: IntRange? = null,
    val pausedByLookup: Boolean = false,
    val statusMessage: String? = null,
    // Anki (estilo Migaku): mapa palavra -> estado + % do episódio
    val ankiStates: Map<String, AnkiState> = emptyMap(),
    val episodeStats: EpisodeWordStats = EpisodeWordStats(),
    val episodeStatsReady: Boolean = false
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as KotoPlayApp
    private val dictRepo = app.dictionaryRepository
    private val historyDao = app.database.mediaHistoryDao()
    private val prefs = app.playerPreferences
    private val ankiRepo = app.ankiRepository
    private val statsRepo = app.statsRepository

    val settings: StateFlow<PlayerSettings> = prefs.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        PlayerSettings()
    )

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val tokenCache = object : LinkedHashMap<String, List<SubtitleToken>>(96, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<SubtitleToken>>?): Boolean =
            size > 200
    }

    private fun getCachedTokens(text: String): List<SubtitleToken>? =
        synchronized(tokenCache) { tokenCache[text] }

    private fun putCachedTokens(text: String, tokens: List<SubtitleToken>) {
        synchronized(tokenCache) { tokenCache[text] = tokens }
    }

    private fun clearTokenCache() {
        synchronized(tokenCache) { tokenCache.clear() }
    }

    private var tokenizeJob: Job? = null
    private var embeddedTokenizeJob: Job? = null
    private var prefetchJob: Job? = null
    private var episodeStatsJob: Job? = null
    private var lastAutoPausedCueIndex: Int = -1
    private var lastSavedHistoryAt: Long = 0L
    private var activeCustomHeaders: Map<String, String> = emptyMap()
    // Estatísticas: acumula segundos assistidos e grava a cada 10s
    private var pendingWatchMs: Long = 0L
    private var lastTickAtMs: Long = 0L
    private var lastStatsFlushAt: Long = 0L
    private var statsVideoCounted: Boolean = false

    // Callbacks para o PlayerScreen solicitar ações ao ExoPlayer / YouTube / Demo
    var onCommandSeek: ((Long) -> Unit)? = null
    var onCommandPause: (() -> Unit)? = null
    var onCommandPlay: (() -> Unit)? = null
    var onCommandSpeed: ((Float) -> Unit)? = null
    var onCommandMute: ((Boolean) -> Unit)? = null
    var onCommandSelectAudioTrack: ((groupIndex: Int, trackIndex: Int) -> Unit)? = null
    var onCommandSelectEmbeddedSubTrack: ((groupIndex: Int, trackIndex: Int) -> Unit)? = null
    var onCommandDisableEmbeddedSub: (() -> Unit)? = null

    fun openMedia(request: MediaLaunchRequest) {
        val currentSettings = settings.value
        val ytId = if (request.sourceType == MediaSourceType.YOUTUBE) {
            YouTubeUrlUtils.extractVideoId(request.sourceUri)
        } else null
        val ytError = if (request.sourceType == MediaSourceType.YOUTUBE && ytId == null) {
            "Não foi possível reconhecer o link do YouTube. Verifique o endereço."
        } else null

        val effectiveResumeMs = if (request.resumePositionMs > 0L) {
            request.resumePositionMs
        } else if (request.sourceType == MediaSourceType.YOUTUBE) {
            YouTubeUrlUtils.extractStartSeconds(request.sourceUri) * 1000L
        } else {
            0L
        }

        tokenizeJob?.cancel()
        embeddedTokenizeJob?.cancel()
        prefetchJob?.cancel()
        episodeStatsJob?.cancel()
        clearTokenCache()
        lastAutoPausedCueIndex = -1
        activeCustomHeaders = request.customHeaders
        pendingWatchMs = 0L
        lastTickAtMs = 0L
        lastStatsFlushAt = System.currentTimeMillis()
        statsVideoCounted = false

        _uiState.value = PlayerUiState(
            title = request.title,
            sourceUri = request.sourceUri,
            sourceType = request.sourceType,
            youtubeVideoId = ytId,
            youtubeError = ytError,
            positionMs = effectiveResumeMs,
            durationMs = if (request.sourceType == MediaSourceType.DEMO) 64_500L else 0L,
            playbackSpeed = currentSettings.defaultPlaybackSpeed,
            externalSubChoices = request.externalSubtitleChoices,
            subtitleOffsetMs = request.initialOffsetMs,
            autoPauseEnabled = currentSettings.autoPausePerSubtitle,
            showFurigana = currentSettings.showFurigana,
            secondaryMode = currentSettings.secondarySubMode,
            isPlaying = request.sourceType == MediaSourceType.DEMO
        )

        viewModelScope.launch {
            // Create/update the history row before subtitle loading so a successfully cached
            // external subtitle can replace its temporary server/content URI deterministically.
            saveHistoryRecord(request)
            if (request.sourceType == MediaSourceType.DEMO) {
                loadDemoSubtitles()
            } else {
                request.primarySubUri?.let { subUri ->
                    val hintName = request.primarySubName
                        ?: request.externalSubtitleChoices.firstOrNull { it.uri == subUri }?.name
                    loadSubtitleUri(Uri.parse(subUri), isSecondary = false, customName = hintName)
                }
                request.secondarySubUri?.let { subUri ->
                    val hintName = request.secondarySubName
                        ?: request.externalSubtitleChoices.firstOrNull { it.uri == subUri }?.name
                    loadSubtitleUri(Uri.parse(subUri), isSecondary = true, customName = hintName)
                }
            }
            if (currentSettings.trackStudyStats && !statsVideoCounted) {
                statsVideoCounted = true
                statsRepo.recordVideoWatched()
            }
        }
    }

    private suspend fun loadDemoSubtitles() = withContext(Dispatchers.IO) {
        val jpRaw = app.assets.open("demo_jp.srt").bufferedReader(Charsets.UTF_8).readText()
        val ptRaw = app.assets.open("demo_pt.srt").bufferedReader(Charsets.UTF_8).readText()
        val jpTrack = SubtitleParser.parse(jpRaw, "demo_jp.srt")
        val ptTrack = SubtitleParser.parse(ptRaw, "demo_pt.srt")
        // Pré-tokeniza as primeiras falas para entrar sem nenhum pulo
        for (cue in jpTrack.cues.take(4)) {
            if (cue.text.isNotBlank() && getCachedTokens(cue.text) == null) {
                putCachedTokens(cue.text, tokenizeSubtitleSafely(cue.text))
            }
        }
        _uiState.update {
            it.copy(
                primaryTrack = jpTrack,
                secondaryTrack = ptTrack,
                useEmbeddedPrimarySub = false,
                primarySubDisabled = false
            )
        }
        computeEpisodeStats(jpTrack, _uiState.value.sourceUri)
        onPlaybackTick(850L, 64_500L, forceRefresh = true)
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
                primarySubName = request.primarySubName ?: existing?.primarySubName
                    ?: request.externalSubtitleChoices.firstOrNull { it.uri == request.primarySubUri }?.name,
                secondarySubUri = request.secondarySubUri ?: existing?.secondarySubUri,
                secondarySubName = request.secondarySubName ?: existing?.secondarySubName
                    ?: request.externalSubtitleChoices.firstOrNull { it.uri == request.secondarySubUri }?.name,
                lastPositionMs = request.resumePositionMs.takeIf { it > 0 } ?: (existing?.lastPositionMs ?: 0L),
                durationMs = existing?.durationMs ?: 0L,
                subtitleOffsetMs = request.initialOffsetMs,
                lastPlayedAt = System.currentTimeMillis(),
                totalWordCount = existing?.totalWordCount ?: 0,
                knownWordCount = existing?.knownWordCount ?: 0,
                knownPercent = existing?.knownPercent ?: 0,
                externalSubtitleChoicesJson = request.externalSubtitleChoices
                    .takeIf { it.isNotEmpty() }
                    ?.let { ExternalSubtitlesCodec.encode(it) }
                    ?: existing?.externalSubtitleChoicesJson
                    ?: "[]"
            )
        )
    }

    // ---------- Anki + Estatísticas (estilo Migaku) ----------

    /** Keep subtitle rendering alive if a dictionary or an imported deck contains malformed data. */
    private suspend fun tokenizeSubtitleSafely(text: String): List<SubtitleToken> = try {
        dictRepo.tokenizeSubtitle(text)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        Log.e("PlayerViewModel", "Subtitle tokenization failed; showing plain text", error)
        text.mapIndexed { index, character ->
            SubtitleToken(
                surface = character.toString(),
                startIndex = index,
                endIndex = index + 1,
                isPunctuation = KanaUtils.isPunctuation(character)
            )
        }
    }

    /** Carrega o mapa de conhecimento do Anki para as palavras do episódio. */
    fun refreshAnkiStates(expressions: Collection<String>) {
        if (!settings.value.useAnkiKnowledge) {
            _uiState.update { it.copy(ankiStates = emptyMap()) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val map = try {
                ankiRepo.knowledgeMap(expressions)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("PlayerViewModel", "Anki lookup failed for subtitle words", error)
                return@launch
            }
            if (!settings.value.useAnkiKnowledge || map.isEmpty()) return@launch
            _uiState.update { current -> current.copy(ankiStates = current.ankiStates + map) }
        }
    }

    private fun refreshAnkiStates(tokens: List<SubtitleToken>) {
        val keys = tokens.asSequence()
            .filterNot { it.isPunctuation }
            .flatMap { sequenceOf(it.baseForm, it.surface, it.reading) }
            .filterNotNull()
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
        if (keys.isNotEmpty()) refreshAnkiStates(keys)
    }

    /** Calcula quantas palavras únicas do episódio o usuário sabe (Migaku %). */
    fun computeEpisodeStats(track: SubtitleTrackData, sourceUri: String) {
        episodeStatsJob?.cancel()
        episodeStatsJob = viewModelScope.launch(Dispatchers.IO) {
            val keysByWord = LinkedHashMap<String, LinkedHashSet<String>>()
            for (cue in track.cues) {
                if (cue.text.isBlank()) continue
                val tokens = getCachedTokens(cue.text) ?: tokenizeSubtitleSafely(cue.text)
                putCachedTokens(cue.text, tokens)
                for (token in tokens) {
                    if (token.isPunctuation) continue
                    val key = token.baseForm?.takeIf { it.isNotBlank() } ?: token.surface
                    if (key.isBlank()) continue
                    val lookupKeys = keysByWord.getOrPut(key) { LinkedHashSet() }
                    lookupKeys.add(key)
                    token.baseForm?.takeIf { it.isNotBlank() }?.let(lookupKeys::add)
                    token.surface.takeIf { it.isNotBlank() }?.let(lookupKeys::add)
                    token.reading?.takeIf { it.isNotBlank() }?.let(lookupKeys::add)
                }
            }
            if (keysByWord.isEmpty()) {
                _uiState.update {
                    it.copy(ankiStates = emptyMap(), episodeStats = EpisodeWordStats(), episodeStatsReady = false)
                }
                if (sourceUri.isNotBlank()) historyDao.updateWordStats(sourceUri, 0, 0, 0)
                return@launch
            }
            val ankiCount = try {
                ankiRepo.count()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("PlayerViewModel", "Could not read the Anki collection", error)
                _uiState.update { it.copy(ankiStates = emptyMap(), episodeStatsReady = false) }
                return@launch
            }
            val knowledge = if (ankiCount == 0) {
                emptyMap()
            } else try {
                ankiRepo.knowledgeMap(keysByWord.values.flatten())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                Log.e("PlayerViewModel", "Could not calculate episode Anki statistics", error)
                _uiState.update { it.copy(ankiStates = emptyMap(), episodeStatsReady = false) }
                return@launch
            }
            var mature = 0; var young = 0; var learning = 0; var newW = 0
            for (lookupKeys in keysByWord.values) {
                val state = lookupKeys.firstNotNullOfOrNull { knowledge[it] }
                when (state) {
                    AnkiState.MATURE -> mature++
                    AnkiState.YOUNG -> young++
                    AnkiState.LEARNING -> learning++
                    AnkiState.NEW -> newW++
                    null -> { /* unknown: contado abaixo */ }
                    AnkiState.SUSPENDED -> { /* ignora suspensas */ }
                }
            }
            val total = keysByWord.size
            val known = mature + young
            val unknown = (total - known - learning - newW).coerceAtLeast(0)
            val stats = EpisodeWordStats(
                total = total, mature = mature, young = young,
                learning = learning, newWords = newW, unknown = unknown
            )
            _uiState.update { it.copy(ankiStates = knowledge, episodeStats = stats, episodeStatsReady = true) }
            if (sourceUri.isNotBlank()) {
                historyDao.updateWordStats(sourceUri, total, known, stats.knownPercent)
            }
        }
    }

    /** Acumula tempo assistido e grava no banco a cada ~10s (streak). */
    fun accumulateWatchTime(nowMs: Long, isPlaying: Boolean) {
        if (lastTickAtMs > 0L && isPlaying && settings.value.trackStudyStats) {
            pendingWatchMs += (nowMs - lastTickAtMs).coerceIn(0L, 2000L)
        }
        lastTickAtMs = nowMs
        if (nowMs - lastStatsFlushAt >= 10_000L && pendingWatchMs >= 1000L) {
            val toFlush = pendingWatchMs / 1000L
            pendingWatchMs %= 1000L
            lastStatsFlushAt = nowMs
            viewModelScope.launch(Dispatchers.IO) {
                statsRepo.recordWatchSeconds(toFlush)
            }
        }
    }

    fun flushWatchTime() {
        if (pendingWatchMs < 1000L) return
        val toFlush = pendingWatchMs / 1000L
        pendingWatchMs = 0L
        viewModelScope.launch(Dispatchers.IO) {
            statsRepo.recordWatchSeconds(toFlush)
        }
    }

    fun loadSubtitleUri(uri: Uri, isSecondary: Boolean, customName: String? = null) {
        val mediaAtRequest = _uiState.value
        val sourceMediaUri = mediaAtRequest.sourceUri
        val subtitleHeaders = activeCustomHeaders.toMap()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val scheme = uri.scheme?.lowercase().orEmpty()
                val fileName = customName?.takeIf { it.isNotBlank() }
                    ?: resolveFileName(uri)
                    ?: "legenda.srt"
                val bytes = when (scheme) {
                    "http", "https" -> downloadRemoteBytes(uri.toString(), subtitleHeaders)
                    "file" -> File(uri.path ?: error("Caminho de legenda inválido"))
                        .inputStream().use { it.readLimitedSubtitleBytes() }
                    else -> app.contentResolver.openInputStream(uri)?.use { it.readLimitedSubtitleBytes() }
                        ?: error("Não foi possível ler o arquivo de legenda.")
                }
                val text = decodeSubtitleBytes(bytes)
                val parsed = SubtitleParser.parse(text, fileName)
                if (parsed.cues.isEmpty()) {
                    error("Nenhuma fala encontrada em $fileName")
                }
                if (_uiState.value.sourceUri != sourceMediaUri) return@runCatching
                // Keep a private copy so an external app/server URI (or temporary SAF grant)
                // remains playable from history after its original access expires.
                val historySubtitleUri = runCatching {
                    persistSubtitleForHistory(bytes, fileName, uri, isSecondary, sourceMediaUri)
                }.onFailure { error ->
                    Log.w("PlayerViewModel", "Could not cache subtitle for history", error)
                }.getOrDefault(uri)

                if (!isSecondary) {
                    clearTokenCache()
                    val curPos = _uiState.value.positionMs
                    val curOff = _uiState.value.subtitleOffsetMs
                    val startIdx = parsed.cues.findActiveIndex(curPos, curOff).coerceAtLeast(0)
                    for (i in startIdx until minOf(parsed.cues.size, startIdx + 3)) {
                        val t = parsed.cues[i].text
                        if (t.isNotBlank()) {
                            putCachedTokens(t, tokenizeSubtitleSafely(t))
                        }
                    }
                }

                var isStillCurrent = false
                _uiState.update { state ->
                    if (state.sourceUri != sourceMediaUri) {
                        state
                    } else {
                        isStillCurrent = true
                        if (isSecondary) {
                            state.copy(
                                secondaryTrack = parsed,
                                statusMessage = "Legenda 2ª carregada: ${parsed.cues.size} falas"
                            )
                        } else {
                            state.copy(
                                primaryTrack = parsed,
                                activeExternalSubUri = uri.toString(),
                                useEmbeddedPrimarySub = false,
                                primarySubDisabled = false,
                                hasBitmapEmbeddedCue = false,
                                activePrimaryIndex = -1,
                                statusMessage = "Legenda carregada: ${parsed.cues.size} falas (${parsed.format.name})"
                            )
                        }
                    }
                }
                if (!isStillCurrent) return@runCatching

                if (!isSecondary) {
                    onCommandDisableEmbeddedSub?.invoke()
                }

                // Atualiza histórico com URI da legenda
                val src = sourceMediaUri
                if (src.isNotBlank()) {
                    val existing = historyDao.findByUri(src)
                    val base = existing ?: MediaHistoryEntity(
                        title = mediaAtRequest.title,
                        sourceUri = src,
                        sourceType = mediaAtRequest.sourceType.name,
                        lastPositionMs = mediaAtRequest.positionMs,
                        durationMs = mediaAtRequest.durationMs,
                        subtitleOffsetMs = mediaAtRequest.subtitleOffsetMs,
                        externalSubtitleChoicesJson = ExternalSubtitlesCodec.encode(mediaAtRequest.externalSubChoices)
                    )
                    val updated = if (isSecondary) {
                        base.copy(
                            secondarySubUri = historySubtitleUri.toString(),
                            secondarySubName = fileName
                        )
                    } else {
                        base.copy(
                            primarySubUri = historySubtitleUri.toString(),
                            primarySubName = fileName
                        )
                    }
                    historyDao.upsert(updated)
                }

                if (_uiState.value.sourceUri != sourceMediaUri) return@runCatching
                if (!isSecondary) {
                    computeEpisodeStats(parsed, sourceMediaUri)
                }
                val cur = _uiState.value
                onPlaybackTick(cur.positionMs, cur.durationMs, forceRefresh = true)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                if (_uiState.value.sourceUri == sourceMediaUri) {
                    _uiState.update { it.copy(statusMessage = "Erro na legenda: ${err.message}") }
                }
            }
        }
    }

    private fun persistSubtitleForHistory(
        bytes: ByteArray,
        fileName: String,
        sourceUri: Uri,
        isSecondary: Boolean,
        sourceMediaUri: String
    ): Uri {
        val cacheDir = File(app.filesDir, "history_subtitles")
        if (!cacheDir.exists() && !cacheDir.mkdirs()) {
            error("Não foi possível criar o cache de legendas")
        }

        if (sourceUri.scheme.equals("file", ignoreCase = true)) {
            val sourceFile = sourceUri.path?.let(::File)
            if (sourceFile != null && sourceFile.canonicalFile.parentFile == cacheDir.canonicalFile) {
                return sourceUri
            }
        }

        val extension = fileName.substringAfterLast('.', "")
            .lowercase()
            .filter(Char::isLetterOrDigit)
            .take(8)
            .ifBlank { "sub" }
        val slot = if (isSecondary) "secondary" else "primary"
        val key = MessageDigest.getInstance("SHA-256")
            .digest("$sourceMediaUri|$slot".toByteArray(Charsets.UTF_8))
            .take(16)
            .joinToString("") { Integer.toHexString(it.toInt() and 0xFF).padStart(2, '0') }
        val destination = File(cacheDir, "$key.$extension")
        val alreadyMatches = destination.isFile && destination.length() == bytes.size.toLong() &&
            runCatching { destination.inputStream().use { it.readLimitedSubtitleBytes().contentEquals(bytes) } }
                .getOrDefault(false)
        if (!alreadyMatches) {
            val temporary = File(cacheDir, ".$key.tmp")
            temporary.outputStream().use { it.write(bytes) }
            if (!temporary.renameTo(destination)) {
                temporary.copyTo(destination, overwrite = true)
                temporary.delete()
            }
        }
        return Uri.fromFile(destination)
    }

    private fun downloadRemoteBytes(urlStr: String, headers: Map<String, String>): ByteArray {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            requestMethod = "GET"
            for ((k, v) in headers) {
                setRequestProperty(k, v)
            }
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                error("HTTP $code ao baixar legenda remota")
            }
            if (conn.contentLengthLong > MAX_SUBTITLE_BYTES.toLong()) {
                throw SubtitleSizeLimitExceededException(MAX_SUBTITLE_BYTES)
            }
            conn.inputStream.use { it.readLimitedSubtitleBytes() }
        } finally {
            conn.disconnect()
        }
    }

    fun selectExternalSubHint(hint: ExternalSubHint) {
        loadSubtitleUri(Uri.parse(hint.uri), isSecondary = false, customName = hint.name)
    }

    fun setYoutubeError(message: String?) {
        _uiState.update { it.copy(youtubeError = message) }
    }

    fun setAnkiColoringEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.update { it.copy(useAnkiKnowledge = enabled) }
            if (!enabled) {
                _uiState.update { it.copy(ankiStates = emptyMap()) }
            } else {
                settings.first { it.useAnkiKnowledge }
                val current = _uiState.value
                refreshAnkiStates(current.activeTokens)
                current.primaryTrack?.takeIf { !current.useEmbeddedPrimarySub }?.let { track ->
                    computeEpisodeStats(track, current.sourceUri)
                }
            }
            showToast(if (enabled) "Cores do Anki ativadas" else "Cores do Anki desativadas")
        }
    }

    fun toggleSubtitleBackground() {
        viewModelScope.launch {
            var nextState = true
            prefs.update {
                nextState = !it.showSubtitleBackground
                it.copy(showSubtitleBackground = nextState)
            }
            showToast(if (nextState) "Fundo da legenda ativado" else "Fundo da legenda desligado")
        }
    }

    /** Alterna em reprodução a preferência persistida de ocultar as legendas junto dos controles. */
    fun toggleSubtitlesFollowControls() {
        viewModelScope.launch {
            var enabled = false
            prefs.update {
                enabled = !it.subtitlesFollowControls
                it.copy(subtitlesFollowControls = enabled)
            }
            _uiState.update { state ->
                state.copy(
                    statusMessage = if (enabled) {
                        "Legendas acompanham os controles"
                    } else {
                        "Legendas permanecem visíveis com os controles ocultos"
                    }
                )
            }
        }
    }

    fun cycleSubtitleOutline() {
        viewModelScope.launch {
            var nextMode = SubtitleOutlineMode.SOFT
            prefs.update {
                nextMode = when (it.subtitleOutlineMode) {
                    SubtitleOutlineMode.NONE -> SubtitleOutlineMode.SOFT
                    SubtitleOutlineMode.SOFT -> SubtitleOutlineMode.STRONG
                    SubtitleOutlineMode.STRONG -> SubtitleOutlineMode.NONE
                }
                it.copy(subtitleOutlineMode = nextMode)
            }
            showToast("Contorno da legenda: ${nextMode.label}")
        }
    }

    fun onTracksUpdated(
        audio: List<EmbeddedTrackOption>,
        text: List<EmbeddedTrackOption>
    ) {
        _uiState.update { state ->
            state.copy(
                audioTracks = audio,
                embeddedSubTracks = text
            )
        }
    }

    fun selectAudioTrack(option: EmbeddedTrackOption) {
        onCommandSelectAudioTrack?.invoke(option.groupIndex, option.trackIndex)
        _uiState.update {
            it.copy(
                audioTracks = it.audioTracks.map { t ->
                    t.copy(isSelected = t.groupIndex == option.groupIndex && t.trackIndex == option.trackIndex)
                },
                statusMessage = "Áudio: ${option.label}"
            )
        }
    }

    fun selectEmbeddedSubtitleTrack(option: EmbeddedTrackOption) {
        embeddedTokenizeJob?.cancel()
        _uiState.update {
            it.copy(
                useEmbeddedPrimarySub = true,
                primarySubDisabled = false,
                embeddedCueText = "",
                activeTokens = emptyList(),
                activeTokensText = "",
                hasBitmapEmbeddedCue = option.isImageSubtitle,
                embeddedSubTracks = it.embeddedSubTracks.map { t ->
                    t.copy(isSelected = t.groupIndex == option.groupIndex && t.trackIndex == option.trackIndex)
                },
                statusMessage = if (option.isImageSubtitle) {
                    "Legenda: ${option.label} (imagem — não clicável)"
                } else {
                    "Legenda: ${option.label}"
                }
            )
        }
        onCommandSelectEmbeddedSubTrack?.invoke(option.groupIndex, option.trackIndex)
    }

    fun selectExternalPrimarySubtitle() {
        val track = _uiState.value.primaryTrack ?: return
        embeddedTokenizeJob?.cancel()
        _uiState.update {
            it.copy(
                useEmbeddedPrimarySub = false,
                primarySubDisabled = false,
                hasBitmapEmbeddedCue = false,
                activePrimaryIndex = -1,
                statusMessage = "Legenda externa: ${track.name}"
            )
        }
        onCommandDisableEmbeddedSub?.invoke()
        val cur = _uiState.value
        onPlaybackTick(cur.positionMs, cur.durationMs, forceRefresh = true)
    }

    fun disablePrimarySubtitle() {
        tokenizeJob?.cancel()
        embeddedTokenizeJob?.cancel()
        _uiState.update {
            it.copy(
                primarySubDisabled = true,
                embeddedCueText = "",
                activeTokens = emptyList(),
                activeTokensText = "",
                hasBitmapEmbeddedCue = false,
                embeddedSubTracks = it.embeddedSubTracks.map { t -> t.copy(isSelected = false) },
                statusMessage = "Legenda principal desativada"
            )
        }
        onCommandDisableEmbeddedSub?.invoke()
    }

    fun clearSecondarySubtitle() {
        _uiState.update {
            it.copy(
                secondaryTrack = null,
                activeSecondaryText = "",
                statusMessage = "Legenda secundária removida"
            )
        }
    }

    fun onEmbeddedCueChanged(rawText: String, hasBitmap: Boolean = false) {
        val state = _uiState.value
        if (state.primarySubDisabled) return
        if (state.primaryTrack != null && !state.useEmbeddedPrimarySub) return

        val cleaned = if (rawText.isNotBlank()) SubtitleParser.cleanInlineText(rawText) else ""
        val showBitmap = hasBitmap && cleaned.isEmpty()

        if (cleaned == state.embeddedCueText && showBitmap == state.hasBitmapEmbeddedCue) return

        embeddedTokenizeJob?.cancel()
        if (cleaned.isEmpty()) {
            _uiState.update {
                it.copy(
                    embeddedCueText = "",
                    activeTokens = emptyList(),
                    activeTokensText = "",
                    hasBitmapEmbeddedCue = showBitmap
                )
            }
            return
        }

        // Se já está no cache, publica texto e tokens juntos no mesmo frame (zero pulo)
        val cached = getCachedTokens(cleaned)
        if (cached != null) {
            _uiState.update {
                it.copy(
                    embeddedCueText = cleaned,
                    activeTokens = cached,
                    activeTokensText = cleaned,
                    hasBitmapEmbeddedCue = false
                )
            }
            refreshAnkiStates(cached)
            return
        }

        // Tokeniza primeiro e atualiza texto + furigana atomicamente para eliminar o "pulinho"
        embeddedTokenizeJob = viewModelScope.launch {
            val tokens = tokenizeSubtitleSafely(cleaned)
            putCachedTokens(cleaned, tokens)
            var isStillCurrent = false
            _uiState.update { cur ->
                if (cur.primarySubDisabled || (cur.primaryTrack != null && !cur.useEmbeddedPrimarySub)) {
                    cur
                } else {
                    isStillCurrent = true
                    cur.copy(
                        embeddedCueText = cleaned,
                        activeTokens = tokens,
                        activeTokensText = cleaned,
                        hasBitmapEmbeddedCue = false
                    )
                }
            }
            if (isStillCurrent) refreshAnkiStates(tokens)
        }
    }

    fun onPlayingChanged(playing: Boolean) {
        _uiState.update { it.copy(isPlaying = playing) }
    }

    fun onPlaybackTick(positionMs: Long, durationMs: Long, forceRefresh: Boolean = false) {
        val state = _uiState.value
        accumulateWatchTime(System.currentTimeMillis(), state.isPlaying)
        val usingExternalPrimary = !state.primarySubDisabled &&
            state.primaryTrack != null &&
            !state.useEmbeddedPrimarySub
        val cues = if (usingExternalPrimary) state.primaryTrack?.cues.orEmpty() else emptyList()
        val secCues = state.secondaryTrack?.cues.orEmpty()
        val offset = state.subtitleOffsetMs

        // Loop da frase atual (para legendas externas com timestamps conhecidos)
        if (usingExternalPrimary && state.loopCurrentCue && state.isPlaying && state.activePrimaryIndex in cues.indices) {
            val activeCue = cues[state.activePrimaryIndex]
            val endWithOffset = activeCue.endMs + offset
            if (positionMs >= endWithOffset - 40L) {
                val target = (activeCue.startMs + offset).coerceAtLeast(0L)
                onCommandSeek?.invoke(target)
                return
            }
        }

        // Auto-pause ao terminar a legenda atual
        if (usingExternalPrimary && state.autoPauseEnabled && state.isPlaying && state.activePrimaryIndex in cues.indices) {
            val activeCue = cues[state.activePrimaryIndex]
            val endWithOffset = activeCue.endMs + offset
            if (positionMs >= endWithOffset - 60L && lastAutoPausedCueIndex != state.activePrimaryIndex) {
                lastAutoPausedCueIndex = state.activePrimaryIndex
                onCommandPause?.invoke()
                _uiState.update { it.copy(isPlaying = false, positionMs = positionMs) }
                return
            }
        }

        val newPrimaryIdx = if (usingExternalPrimary && cues.isNotEmpty()) {
            cues.findActiveIndex(positionMs, offset)
        } else -1
        val secIdx = if (secCues.isNotEmpty()) secCues.findActiveIndex(positionMs, offset) else -1
        val newSecText = if (secIdx in secCues.indices) secCues[secIdx].text else ""

        val primaryChanged = usingExternalPrimary && (forceRefresh || newPrimaryIdx != state.activePrimaryIndex)
        val newCueText = if (primaryChanged && newPrimaryIdx in cues.indices) cues[newPrimaryIdx].text else null
        val cachedForNew = if (newCueText != null) getCachedTokens(newCueText) else null

        _uiState.update { cur ->
            val updatedTokens: List<SubtitleToken>
            val updatedTokensText: String
            when {
                !primaryChanged -> {
                    updatedTokens = cur.activeTokens
                    updatedTokensText = cur.activeTokensText
                }
                newCueText == null -> {
                    updatedTokens = emptyList()
                    updatedTokensText = ""
                }
                cachedForNew != null -> {
                    updatedTokens = cachedForNew
                    updatedTokensText = newCueText
                }
                else -> {
                    updatedTokens = emptyList()
                    updatedTokensText = ""
                }
            }
            cur.copy(
                positionMs = positionMs,
                durationMs = if (durationMs > 0) durationMs else cur.durationMs,
                activePrimaryIndex = newPrimaryIdx,
                activeSecondaryText = newSecText,
                activeTokens = updatedTokens,
                activeTokensText = updatedTokensText,
                secondaryRevealedForCue = if (primaryChanged) false else cur.secondaryRevealedForCue
            )
        }

        if (primaryChanged) {
            if (newCueText != null) {
                if (newPrimaryIdx != lastAutoPausedCueIndex) {
                    lastAutoPausedCueIndex = -1
                }
                if (cachedForNew == null) {
                    requestTokenization(newCueText)
                } else {
                    refreshAnkiStates(cachedForNew)
                }
                prefetchUpcomingCues(cues, newPrimaryIdx)
            } else {
                tokenizeJob?.cancel()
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
        getCachedTokens(text)?.let { cached ->
            var isStillCurrent = false
            _uiState.update { cur ->
                if (currentPrimarySubtitleText(cur) == text) {
                    isStillCurrent = true
                    cur.copy(activeTokens = cached, activeTokensText = text)
                } else cur
            }
            if (isStillCurrent) refreshAnkiStates(cached)
            return
        }
        tokenizeJob?.cancel()
        tokenizeJob = viewModelScope.launch {
            val tokens = tokenizeSubtitleSafely(text)
            putCachedTokens(text, tokens)
            var isStillCurrent = false
            _uiState.update { cur ->
                if (currentPrimarySubtitleText(cur) == text) {
                    isStillCurrent = true
                    cur.copy(activeTokens = tokens, activeTokensText = text)
                } else cur
            }
            if (isStillCurrent) refreshAnkiStates(tokens)
        }
    }

    private fun prefetchUpcomingCues(cues: List<SubtitleCue>, currentIdx: Int) {
        val nextTexts = (1..4)
            .mapNotNull { offset -> cues.getOrNull(currentIdx + offset)?.text }
            .filter { it.isNotBlank() && getCachedTokens(it) == null }
        if (nextTexts.isEmpty()) return

        prefetchJob?.cancel()
        prefetchJob = viewModelScope.launch(Dispatchers.IO) {
            for (t in nextTexts) {
                if (getCachedTokens(t) == null) {
                    val tokens = tokenizeSubtitleSafely(t)
                    putCachedTokens(t, tokens)
                }
            }
        }
    }

    private fun currentPrimarySubtitleText(state: PlayerUiState): String {
        if (state.primarySubDisabled) return ""
        val cues = state.primaryTrack?.cues
        return if (cues != null && !state.useEmbeddedPrimarySub) {
            if (state.activePrimaryIndex in cues.indices) cues[state.activePrimaryIndex].text else ""
        } else {
            state.embeddedCueText
        }
    }

    fun currentPrimarySubtitleText(): String = currentPrimarySubtitleText(_uiState.value)

    fun isUsingNativeBitmapSubtitle(): Boolean {
        val state = _uiState.value
        if (state.primarySubDisabled) return false
        val usingEmbedded = state.primaryTrack == null || state.useEmbeddedPrimarySub
        return usingEmbedded && state.hasBitmapEmbeddedCue
    }

    fun activeSubtitleSummary(): String {
        val state = _uiState.value
        if (state.primarySubDisabled) return "Legenda desativada"
        val external = state.primaryTrack
        if (external != null && !state.useEmbeddedPrimarySub) {
            val off = if (state.subtitleOffsetMs != 0L) " • ${if (state.subtitleOffsetMs > 0) "+" else ""}${state.subtitleOffsetMs}ms" else ""
            return "${external.name} (${external.cues.size} falas)$off"
        }
        val selectedEmb = state.embeddedSubTracks.firstOrNull { it.isSelected }
        if (selectedEmb != null) {
            return "Embutida: ${selectedEmb.label}"
        }
        val totalAvail = state.embeddedSubTracks.size + state.externalSubChoices.size
        return if (totalAvail > 0) {
            "$totalAvail legenda(s) disponível(is) (toque em CC)"
        } else {
            "Sem legenda (toque em CC)"
        }
    }

    fun seekRelativeMs(deltaMs: Long): Long {
        val state = _uiState.value
        val target = if (state.durationMs > 0L) {
            (state.positionMs + deltaMs).coerceIn(0L, state.durationMs)
        } else {
            (state.positionMs + deltaMs).coerceAtLeast(0L)
        }
        lastAutoPausedCueIndex = -1
        onCommandSeek?.invoke(target)
        onPlaybackTick(target, state.durationMs, forceRefresh = true)
        return target
    }

    fun togglePlayPause() {
        if (_uiState.value.isPlaying) {
            onCommandPause?.invoke()
            _uiState.update { it.copy(isPlaying = false) }
        } else {
            onCommandPlay?.invoke()
            _uiState.update { it.copy(isPlaying = true) }
        }
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        _uiState.update {
            it.copy(
                isMuted = next,
                statusMessage = if (next) "Áudio silenciado" else "Áudio ativado"
            )
        }
        onCommandMute?.invoke(next)
    }

    fun toggleLock() {
        _uiState.update {
            val next = !it.isLocked
            it.copy(
                isLocked = next,
                showControls = !next,
                showOffsetSheet = false,
                showTrackDialog = false,
                showTranscript = false,
                statusMessage = if (next) "Tela bloqueada" else "Tela desbloqueada"
            )
        }
    }

    fun cycleResizeMode() {
        _uiState.update {
            val next = when (it.resizeMode) {
                VideoResizeMode.FIT -> VideoResizeMode.ZOOM
                VideoResizeMode.ZOOM -> VideoResizeMode.FILL
                VideoResizeMode.FILL -> VideoResizeMode.FIT
            }
            it.copy(resizeMode = next, statusMessage = "Proporção: ${next.label}")
        }
    }

    fun toggleRemainingTime() {
        _uiState.update { it.copy(showRemainingTime = !it.showRemainingTime) }
    }

    fun setShowTrackDialog(show: Boolean) {
        _uiState.update { it.copy(showTrackDialog = show) }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun lookupToken(token: SubtitleToken) {
        if (token.isPunctuation || _uiState.value.isLocked) return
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
                if (settings.value.trackStudyStats) statsRepo.recordLookup()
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
            if (isFav && settings.value.trackStudyStats) statsRepo.recordSaved()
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
        val cues = if (!state.useEmbeddedPrimarySub) state.primaryTrack?.cues else null
        if (cues.isNullOrEmpty()) {
            val fallbackMs = when {
                delta < 0 -> -5_000L
                delta > 0 -> 5_000L
                else -> -3_000L
            }
            seekRelativeMs(fallbackMs)
            showToast(if (delta == 0) "Voltando 3s" else "${if (fallbackMs > 0) "+" else ""}${fallbackMs / 1000}s")
            return
        }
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
        _uiState.update {
            val next = !it.showFurigana
            it.copy(
                showFurigana = next,
                statusMessage = if (next) "Furigana ativado" else "Furigana oculto"
            )
        }
    }

    fun cycleSecondaryMode() {
        _uiState.update {
            val next = when (it.secondaryMode) {
                SecondarySubMode.VISIBLE -> SecondarySubMode.BLURRED
                SecondarySubMode.BLURRED -> SecondarySubMode.HIDDEN
                SecondarySubMode.HIDDEN -> SecondarySubMode.VISIBLE
            }
            val label = when (next) {
                SecondarySubMode.VISIBLE -> "Legenda 2ª: visível"
                SecondarySubMode.BLURRED -> "Legenda 2ª: borrada (toque p/ revelar)"
                SecondarySubMode.HIDDEN -> "Legenda 2ª: oculta"
            }
            it.copy(secondaryMode = next, statusMessage = label)
        }
    }

    fun revealSecondaryCue() {
        _uiState.update { it.copy(secondaryRevealedForCue = !it.secondaryRevealedForCue) }
    }

    fun setPlaybackSpeed(speed: Float) {
        _uiState.update { it.copy(playbackSpeed = speed, statusMessage = "Velocidade: ${speed}x") }
        onCommandSpeed?.invoke(speed)
    }

    fun toggleControls() {
        _uiState.update { it.copy(showControls = !it.showControls) }
    }

    fun setShowControls(show: Boolean) {
        _uiState.update { it.copy(showControls = show) }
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
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
                return String(bytes, Charsets.UTF_16LE)
            }
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
                return String(bytes, Charsets.UTF_16BE)
            }
        }
        val utf8 = String(bytes, Charsets.UTF_8)
        val replacementCount = utf8.count { it == '\uFFFD' }
        if (replacementCount > 3 && Charset.isSupported("Shift_JIS")) {
            return String(bytes, Charset.forName("Shift_JIS"))
        }
        return utf8
    }
}
