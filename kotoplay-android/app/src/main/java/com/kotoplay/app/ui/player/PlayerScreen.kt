package com.kotoplay.app.ui.player

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.kotoplay.app.data.preferences.SecondarySubMode
import com.kotoplay.app.data.subtitle.formatTimestamp
import com.kotoplay.app.domain.japanese.YouTubeUrlUtils
import com.kotoplay.app.ui.theme.KotoColors
import kotlinx.coroutines.delay
import java.util.Locale

@OptIn(UnstableApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PlayerScreen(
    request: MediaLaunchRequest,
    viewModel: PlayerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    // Text-to-Speech japonês para ouvir a pronúncia no popup do dicionário
    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale.JAPANESE
            }
        }
        instance
    }
    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    // Seletores de legenda externa (.srt, .ass, .vtt)
    val primarySubPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.loadSubtitleUri(uri, isSecondary = false)
        }
    }

    val secondarySubPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            viewModel.loadSubtitleUri(uri, isSecondary = true)
        }
    }

    // Inicia sessão ao abrir
    LaunchedEffect(request.sourceUri, request.sourceType) {
        viewModel.openMedia(request)
    }

    // Auto-ocultar toast de status
    LaunchedEffect(state.statusMessage) {
        if (state.statusMessage != null) {
            delay(2300L)
            viewModel.clearStatusMessage()
        }
    }

    // === Engine 1: Media3 ExoPlayer (LOCAL / STREAM) ===
    val exoPlayer = remember(request.sourceUri, request.sourceType) {
        if (request.sourceType == MediaSourceType.LOCAL || request.sourceType == MediaSourceType.STREAM) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.parse(request.sourceUri)))
                prepare()
                if (request.resumePositionMs > 0L) seekTo(request.resumePositionMs)
                playWhenReady = true
            }
        } else null
    }

    DisposableEffect(exoPlayer) {
        if (exoPlayer == null) return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                viewModel.onPlayingChanged(isPlaying)
            }

            override fun onCues(cueGroup: CueGroup) {
                val text = cueGroup.cues.mapNotNull { it.text?.toString() }.joinToString("\n")
                viewModel.onEmbeddedCueChanged(text)
            }
        }
        exoPlayer.addListener(listener)
        viewModel.onCommandSeek = { ms -> exoPlayer.seekTo(ms) }
        viewModel.onCommandPause = { exoPlayer.pause() }
        viewModel.onCommandPlay = { exoPlayer.play() }
        viewModel.onCommandSpeed = { sp -> exoPlayer.playbackParameters = PlaybackParameters(sp) }

        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Tick de sincronização para ExoPlayer
    LaunchedEffect(exoPlayer) {
        if (exoPlayer == null) return@LaunchedEffect
        while (true) {
            val dur = exoPlayer.duration.coerceAtLeast(0L)
            viewModel.onPlaybackTick(exoPlayer.currentPosition.coerceAtLeast(0L), dur)
            delay(80L)
        }
    }

    // === Engine 2: Demo Player Offline (64.5s) ===
    var demoPosMs by remember(request.sourceType) { mutableLongStateOf(0L) }
    var demoPlaying by remember(request.sourceType) { mutableStateOf(request.sourceType == MediaSourceType.DEMO) }
    var demoSpeed by remember(request.sourceType) { mutableFloatStateOf(1f) }

    LaunchedEffect(request.sourceType) {
        if (request.sourceType != MediaSourceType.DEMO) return@LaunchedEffect
        viewModel.onCommandSeek = { ms ->
            demoPosMs = ms.coerceIn(0L, 64_500L)
            viewModel.onPlaybackTick(demoPosMs, 64_500L, forceRefresh = true)
        }
        viewModel.onCommandPause = {
            demoPlaying = false
            viewModel.onPlayingChanged(false)
        }
        viewModel.onCommandPlay = {
            demoPlaying = true
            viewModel.onPlayingChanged(true)
        }
        viewModel.onCommandSpeed = { sp -> demoSpeed = sp }

        while (true) {
            if (demoPlaying) {
                demoPosMs = (demoPosMs + (80L * demoSpeed).toLong()) % 64_500L
                viewModel.onPlaybackTick(demoPosMs, 64_500L)
            }
            delay(80L)
        }
    }

    // === Engine 3: Referência do WebView do YouTube ===
    var ytWebView by remember { mutableStateOf<WebView?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            ytWebView?.stopLoading()
            ytWebView?.destroy()
            ytWebView = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (state.lookupResponse != null) {
                    viewModel.dismissLookup()
                } else {
                    viewModel.toggleControls()
                }
            }
    ) {
        // Superfície de vídeo
        when (request.sourceType) {
            MediaSourceType.LOCAL, MediaSourceType.STREAM -> {
                if (exoPlayer != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                                subtitleView?.visibility = android.view.View.GONE
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            MediaSourceType.YOUTUBE -> {
                val videoId = state.youtubeVideoId
                if (videoId != null) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                this.settings.javaScriptEnabled = true
                                this.settings.domStorageEnabled = true
                                this.settings.mediaPlaybackRequiresUserGesture = false
                                this.settings.cacheMode = WebSettings.LOAD_DEFAULT
                                webChromeClient = WebChromeClient()
                                webViewClient = WebViewClient()
                                addJavascriptInterface(
                                    YouTubeBridge(
                                        onReadyCb = { dur -> post { viewModel.onPlaybackTick(0L, dur) } },
                                        onStateCb = { ytState -> post { viewModel.onPlayingChanged(ytState == 1) } },
                                        onTimeCb = { pos, dur -> post { viewModel.onPlaybackTick(pos, dur) } }
                                    ),
                                    "KotoYT"
                                )
                                loadDataWithBaseURL(
                                    "https://www.youtube.com",
                                    YouTubeUrlUtils.buildEmbedHtml(videoId, (request.resumePositionMs / 1000L).toInt()),
                                    "text/html",
                                    "utf-8",
                                    null
                                )
                                ytWebView = this
                                viewModel.onCommandPlay = { post { evaluateJavascript("kotoPlay()", null) } }
                                viewModel.onCommandPause = { post { evaluateJavascript("kotoPause()", null) } }
                                viewModel.onCommandSeek = { ms ->
                                    val sec = ms / 1000.0
                                    post { evaluateJavascript("kotoSeek($sec)", null) }
                                }
                                viewModel.onCommandSpeed = { sp ->
                                    post { evaluateJavascript("kotoSetSpeed($sp)", null) }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            MediaSourceType.DEMO -> {
                DemoSceneBackdrop(positionMs = state.positionMs)
            }
        }

        // Gradientes sutis quando os controles estão visíveis
        AnimatedVisibility(
            visible = state.showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))
                            )
                        )
                )
            }
        }

        // Barra superior
        AnimatedVisibility(
            visible = state.showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            var showSpeedMenu by remember { mutableStateOf(false) }
            var showSubMenu by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.title.ifBlank { "KotoPlay" },
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subLabel = state.primaryTrack?.let {
                        "${it.name} (${it.cues.size} falas)" + if (state.subtitleOffsetMs != 0L) " • ${state.subtitleOffsetMs}ms" else ""
                    } ?: "Sem legenda externa (toque em CC)"
                    Text(
                        text = subLabel,
                        color = KotoColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Menu de Legendas (.srt / .ass / .vtt)
                Box {
                    IconButton(onClick = { showSubMenu = true }) {
                        Icon(Icons.Default.ClosedCaption, contentDescription = "Legendas", tint = Color.White)
                    }
                    DropdownMenu(
                        expanded = showSubMenu,
                        onDismissRequest = { showSubMenu = false },
                        containerColor = KotoColors.InkCard
                    ) {
                        DropdownMenuItem(
                            text = { Text("Importar legenda JP (SRT/ASS/VTT)", color = KotoColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Subtitles, null, tint = KotoColors.Vermilion) },
                            onClick = {
                                showSubMenu = false
                                primarySubPicker.launch(arrayOf("*/*"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Importar legenda 2ª (PT/EN)", color = KotoColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Translate, null, tint = KotoColors.Amber) },
                            onClick = {
                                showSubMenu = false
                                secondarySubPicker.launch(arrayOf("*/*"))
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (state.showFurigana) "Ocultar Furigana" else "Mostrar Furigana",
                                    color = KotoColors.TextPrimary
                                )
                            },
                            onClick = {
                                showSubMenu = false
                                viewModel.toggleFurigana()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                val modeName = when (state.secondaryMode) {
                                    SecondarySubMode.VISIBLE -> "Visível"
                                    SecondarySubMode.BLURRED -> "Borrada"
                                    SecondarySubMode.HIDDEN -> "Oculta"
                                }
                                Text("Legenda 2ª: $modeName", color = KotoColors.TextPrimary)
                            },
                            onClick = {
                                showSubMenu = false
                                viewModel.cycleSecondaryMode()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Ajustar sincronia (offset ms)", color = KotoColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Timer, null, tint = KotoColors.Matcha) },
                            onClick = {
                                showSubMenu = false
                                viewModel.setShowOffsetSheet(!state.showOffsetSheet)
                            }
                        )
                    }
                }

                // Velocidade
                Box {
                    IconButton(onClick = { showSpeedMenu = true }) {
                        Icon(Icons.Default.Speed, contentDescription = "Velocidade", tint = Color.White)
                    }
                    DropdownMenu(
                        expanded = showSpeedMenu,
                        onDismissRequest = { showSpeedMenu = false },
                        containerColor = KotoColors.InkCard
                    ) {
                        listOf(0.5f, 0.75f, 0.85f, 1.0f, 1.25f, 1.5f).forEach { sp ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${sp}x",
                                        color = if (state.playbackSpeed == sp) KotoColors.Vermilion else KotoColors.TextPrimary,
                                        fontWeight = if (state.playbackSpeed == sp) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    showSpeedMenu = false
                                    viewModel.setPlaybackSpeed(sp)
                                }
                            )
                        }
                    }
                }

                // Transcript
                IconButton(onClick = { viewModel.setShowTranscript(!state.showTranscript) }) {
                    Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Transcrição", tint = Color.White)
                }
            }
        }

        // Toast flutuante de status
        AnimatedVisibility(
            visible = state.statusMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 60.dp)
        ) {
            Surface(
                color = KotoColors.InkCard.copy(alpha = 0.94f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = state.statusMessage.orEmpty(),
                    color = KotoColors.TextPrimary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Legendas interativas clicáveis (sobe automaticamente quando controles ou popup abrem)
        val bottomPadding = when {
            state.lookupResponse != null -> 392.dp
            state.showControls -> 132.dp
            else -> 28.dp
        }
        InteractiveSubtitleBar(
            tokens = state.activeTokens,
            rawText = viewModel.currentPrimarySubtitleText(),
            secondaryText = state.activeSecondaryText,
            showFurigana = state.showFurigana,
            fontSizeSp = settings.subtitleFontSizeSp,
            secondaryFontSizeSp = settings.secondaryFontSizeSp,
            bgOpacity = settings.subtitleBgOpacity,
            secondaryMode = state.secondaryMode,
            secondaryRevealed = state.secondaryRevealedForCue,
            selectedRange = state.selectedRange,
            onTokenClick = { token -> viewModel.lookupToken(token) },
            onRevealSecondary = { viewModel.revealSecondaryCue() },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = bottomPadding)
        )

        // Barra rápida de Offset (sincronia de legenda em ms)
        AnimatedVisibility(
            visible = state.showOffsetSheet && state.lookupResponse == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 60.dp, end = 12.dp)
        ) {
            Surface(
                color = KotoColors.InkSurface.copy(alpha = 0.96f),
                shape = RoundedCornerShape(14.dp),
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Offset: ${if (state.subtitleOffsetMs >= 0) "+" else ""}${state.subtitleOffsetMs} ms",
                        color = KotoColors.Amber,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { viewModel.adjustOffset(-500) }) { Text("-0.5s") }
                        TextButton(onClick = { viewModel.adjustOffset(-100) }) { Text("-0.1s") }
                        TextButton(onClick = { viewModel.resetOffset() }) { Text("0") }
                        TextButton(onClick = { viewModel.adjustOffset(100) }) { Text("+0.1s") }
                        TextButton(onClick = { viewModel.adjustOffset(500) }) { Text("+0.5s") }
                    }
                }
            }
        }

        // Controles inferiores estilo jidoujisho (Fala anterior / Repetir / Play / Próxima / Auto-Pause / Loop)
        AnimatedVisibility(
            visible = state.showControls && state.lookupResponse == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                // Seekbar + timestamps
                val dur = state.durationMs.coerceAtLeast(1L)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatTimestamp(state.positionMs),
                        color = KotoColors.TextPrimary,
                        fontSize = 11.5.sp
                    )
                    Slider(
                        value = (state.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac ->
                            val target = (frac * dur).toLong()
                            viewModel.onCommandSeek?.invoke(target)
                            viewModel.onPlaybackTick(target, state.durationMs)
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = KotoColors.Vermilion,
                            activeTrackColor = KotoColors.Vermilion,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                    )
                    Text(
                        text = formatTimestamp(state.durationMs),
                        color = KotoColors.TextSecondary,
                        fontSize = 11.5.sp
                    )
                }

                // Botões principais de imersão
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TogglePill(
                        label = "AutoP",
                        active = state.autoPauseEnabled,
                        onClick = { viewModel.toggleAutoPause() }
                    )
                    IconButton(onClick = { viewModel.jumpRelativeCue(-1) }) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Fala anterior", tint = Color.White)
                    }
                    IconButton(onClick = { viewModel.jumpRelativeCue(0) }) {
                        Icon(Icons.Default.Replay, contentDescription = "Repetir fala", tint = KotoColors.Amber)
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(KotoColors.Vermilion)
                            .clickable {
                                if (state.isPlaying) viewModel.onCommandPause?.invoke()
                                else viewModel.onCommandPlay?.invoke()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { viewModel.jumpRelativeCue(1) }) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Próxima fala", tint = Color.White)
                    }
                    IconButton(onClick = { viewModel.toggleLoopCue() }) {
                        Icon(
                            Icons.Default.Repeat,
                            contentDescription = "Loop da frase",
                            tint = if (state.loopCurrentCue) KotoColors.Matcha else Color.White.copy(alpha = 0.7f)
                        )
                    }
                    TogglePill(
                        label = "ふり",
                        active = state.showFurigana,
                        onClick = { viewModel.toggleFurigana() }
                    )
                }
            }
        }

        // Popup do Dicionário Yomitan (estilo jidoujisho)
        AnimatedVisibility(
            visible = state.lookupResponse != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        ) {
            state.lookupResponse?.let { resp ->
                DictionaryPopupCard(
                    response = resp,
                    onAdjustWindow = { viewModel.adjustLookupWindow(it) },
                    onShiftStart = { viewModel.shiftLookupStart(it) },
                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                    onSpeak = { text ->
                        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "koto_tts")
                    },
                    onDismiss = { viewModel.dismissLookup() }
                )
            }
        }

        // Gaveta lateral de transcrição
        AnimatedVisibility(
            visible = state.showTranscript,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            TranscriptDrawer(
                cues = state.primaryTrack?.cues.orEmpty(),
                secondaryCues = state.secondaryTrack?.cues.orEmpty(),
                activeIndex = state.activePrimaryIndex,
                onCueClick = { cue ->
                    viewModel.jumpToCue(cue)
                    viewModel.setShowTranscript(false)
                },
                onClose = { viewModel.setShowTranscript(false) }
            )
        }
    }
}

@Composable
private fun TogglePill(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) KotoColors.Vermilion.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.1f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (active) KotoColors.Vermilion else Color.White.copy(alpha = 0.85f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DemoSceneBackdrop(positionMs: Long) {
    val sec = (positionMs / 1000L).toInt()
    val (sceneTitle, sceneSub, colors) = when {
        sec < 18 -> Triple(
            "第一幕 • 東京駅（夕暮れ）",
            "Estação de trem ao pôr do sol — toque em qualquer palavra abaixo!",
            listOf(Color(0xFF1F1638), Color(0xFF6B2D5C), Color(0xFFD96B43), Color(0xFF1A1423))
        )
        sec < 36 -> Triple(
            "第二幕 • 渋谷の雨",
            "Rua chuvosa em Shibuya — teste verbos conjugados como 降ってきた",
            listOf(Color(0xFF0A1026), Color(0xFF132A4F), Color(0xFF2B1B4D), Color(0xFF090D16))
        )
        sec < 50 -> Triple(
            "第三幕 • 京都の喫茶店",
            "Café tranquilo em Kyoto — toque na legenda borrada para revelar o PT",
            listOf(Color(0xFF1E130C), Color(0xFF422818), Color(0xFF2A1A12), Color(0xFF0F0A07))
        )
        else -> Triple(
            "第四幕 • 桜と月夜",
            "Noite de sakura sob a lua — importe seus .mp4/.mkv e dicionários .zip!",
            listOf(Color(0xFF0A1024), Color(0xFF1C274C), Color(0xFF3A2444), Color(0xFF0B0E18))
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 48.dp)
        ) {
            Text(
                text = "MODO DEMO OFFLINE",
                color = KotoColors.Amber,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = sceneTitle,
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = sceneSub,
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 13.sp
            )
        }
    }
}

private class YouTubeBridge(
    private val onReadyCb: (Long) -> Unit,
    private val onStateCb: (Int) -> Unit,
    private val onTimeCb: (Long, Long) -> Unit
) {
    @JavascriptInterface
    fun onReady(durationMs: Long) = onReadyCb(durationMs)

    @JavascriptInterface
    fun onStateChange(ytState: Int) = onStateCb(ytState)

    @JavascriptInterface
    fun onTimeUpdate(posMs: Long, durMs: Long) = onTimeCb(posMs, durMs)

    @JavascriptInterface
    fun onError(code: Int) {
        // Alguns vídeos do YouTube restringem incorporação fora do app oficial
    }
}
