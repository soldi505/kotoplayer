package com.kotoplay.app.ui.player

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.kotoplay.app.KotoPlayApp
import com.kotoplay.app.data.preferences.SecondarySubMode
import com.kotoplay.app.data.subtitle.SubtitleTrackData
import com.kotoplay.app.data.subtitle.formatTimestamp
import com.kotoplay.app.domain.japanese.YouTubeUrlUtils
import com.kotoplay.app.ui.theme.KotoColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PlayerScreen(
    request: MediaLaunchRequest,
    viewModel: PlayerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playerSettings by viewModel.settings.collectAsStateWithLifecycle()

    // Menus locais e aba do seletor de faixas (0 = Áudio, 1 = Legendas)
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var trackDialogInitialTab by remember { mutableIntStateOf(1) }

    // Controle de auto-ocultar HUD após inatividade
    var interactionNonce by remember { mutableIntStateOf(0) }
    val bumpInteraction: () -> Unit = remember {
        { interactionNonce += 1 }
    }

    // Seekbar suave durante arraste
    var isSeeking by remember { mutableStateOf(false) }
    var seekPreviewFraction by remember { mutableFloatStateOf(0f) }

    // Feedback visual de double-tap (-10s / +10s acumulados)
    var seekFeedbackSide by remember { mutableIntStateOf(0) } // -1 esquerda, 1 direita, 0 oculto
    var seekFeedbackAccumSec by remember { mutableIntStateOf(0) }
    var seekFeedbackTrigger by remember { mutableIntStateOf(0) }

    // Feedback visual de gestos verticais (brilho / volume)
    var gestureHudKind by remember { mutableIntStateOf(0) } // 0 oculto, 1 brilho, 2 volume
    var gestureHudFraction by remember { mutableFloatStateOf(0f) }
    var gestureDragging by remember { mutableStateOf(false) }
    var gestureHudTrigger by remember { mutableIntStateOf(0) }

    // Botão de desbloquear visível temporariamente quando tela está bloqueada
    var showUnlockButton by remember { mutableStateOf(false) }
    var unlockHintTrigger by remember { mutableIntStateOf(0) }

    // === Tela cheia imersiva real + iniciar em paisagem + manter tela acesa (respeitando Ajustes) ===
    val latestImmersive by rememberUpdatedState(playerSettings.immersiveFullscreen)

    val applySystemBars: (Boolean) -> Unit = remember(context) {
        { hide ->
            val window = context.findActivity()?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                if (hide) {
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    val hideSystemBars: () -> Unit = remember(applySystemBars) {
        {
            if (latestImmersive) {
                applySystemBars(true)
            }
        }
    }

    // Inicia em modo paisagem lendo o valor real do DataStore (evita girar se o usuário desativou)
    LaunchedEffect(request.sourceUri, request.sourceType) {
        val persisted = (context.applicationContext as KotoPlayApp).playerPreferences.settingsFlow.first()
        if (persisted.startInLandscape) {
            context.findActivity()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    // Reage dinamicamente às chaves de tela cheia e manter tela acesa
    LaunchedEffect(playerSettings.immersiveFullscreen, playerSettings.keepScreenOn) {
        val window = context.findActivity()?.window ?: return@LaunchedEffect
        applySystemBars(playerSettings.immersiveFullscreen)
        if (playerSettings.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    DisposableEffect(view, lifecycleOwner) {
        val activity = context.findActivity()
        val window = activity?.window
        val prevCutoutMode = if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode
        } else null
        val prevBrightness = window?.attributes?.screenBrightness
        val prevOrientation = activity?.requestedOrientation

        if (window != null) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            if (playerSettings.keepScreenOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
        }
        hideSystemBars()

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hideSystemBars()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                window.attributes = window.attributes.apply {
                    if (prevCutoutMode != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode = prevCutoutMode
                    }
                    if (prevBrightness != null) {
                        screenBrightness = prevBrightness
                    }
                }
            }
            if (activity != null && prevOrientation != null) {
                activity.requestedOrientation = prevOrientation
            }
        }
    }

    // Reforça modo imersivo ao fechar menus/diálogos (popups podem fazer a barra reaparecer no Android)
    LaunchedEffect(state.showTrackDialog, showSpeedMenu, showMoreMenu, state.showControls) {
        if (!state.showTrackDialog && !showSpeedMenu && !showMoreMenu) {
            delay(80L)
            hideSystemBars()
        }
    }

    // Botão Voltar físico do Android
    BackHandler {
        when {
            state.lookupResponse != null -> viewModel.dismissLookup()
            state.showTrackDialog -> viewModel.setShowTrackDialog(false)
            state.showTranscript -> viewModel.setShowTranscript(false)
            state.showOffsetSheet -> viewModel.setShowOffsetSheet(false)
            state.isLocked -> {
                showUnlockButton = true
                unlockHintTrigger++
                viewModel.showToast("Tela bloqueada — toque no cadeado para liberar")
            }
            else -> onBack()
        }
    }

    // Text-to-Speech japonês para ouvir a pronúncia no popup do dicionário
    val tts = remember {
        val holder = arrayOfNulls<TextToSpeech>(1)
        val engine = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                holder[0]?.language = Locale.JAPANESE
            }
        }
        holder[0] = engine
        engine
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
        hideSystemBars()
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
        hideSystemBars()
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
            delay(2200L)
            viewModel.clearStatusMessage()
        }
    }

    // Auto-ocultar feedback de double-tap (±10s)
    LaunchedEffect(seekFeedbackTrigger) {
        if (seekFeedbackSide != 0) {
            delay(750L)
            seekFeedbackSide = 0
            seekFeedbackAccumSec = 0
        }
    }

    // Auto-ocultar HUD de brilho/volume
    LaunchedEffect(gestureHudTrigger, gestureDragging) {
        if (gestureHudKind != 0 && !gestureDragging) {
            delay(650L)
            gestureHudKind = 0
        }
    }

    // Auto-ocultar botão de desbloqueio
    LaunchedEffect(unlockHintTrigger, state.isLocked) {
        if (state.isLocked && showUnlockButton) {
            delay(2800L)
            showUnlockButton = false
        } else if (!state.isLocked) {
            showUnlockButton = false
        }
    }

    // Auto-ocultar controles após 4s durante reprodução ativa (se ativado nos Ajustes)
    LaunchedEffect(
        playerSettings.autoHideControls,
        state.showControls,
        state.isPlaying,
        state.lookupResponse,
        state.showTrackDialog,
        state.showTranscript,
        state.showOffsetSheet,
        showSpeedMenu,
        showMoreMenu,
        isSeeking,
        interactionNonce
    ) {
        if (playerSettings.autoHideControls &&
            state.showControls &&
            state.isPlaying &&
            state.lookupResponse == null &&
            !state.showTrackDialog &&
            !state.showTranscript &&
            !state.showOffsetSheet &&
            !showSpeedMenu &&
            !showMoreMenu &&
            !isSeeking
        ) {
            delay(4000L)
            viewModel.setShowControls(false)
        }
    }

    // Helper para disparar busca relativa ±Xs com overlay animado
    val seekStepSec = playerSettings.doubleTapSeekSeconds.coerceIn(3, 60)
    val triggerDoubleTapSeek: (Int) -> Unit = { side ->
        val deltaMs = (if (side < 0) -seekStepSec else seekStepSec) * 1000L
        viewModel.seekRelativeMs(deltaMs)
        if (seekFeedbackSide == side) {
            seekFeedbackAccumSec += seekStepSec
        } else {
            seekFeedbackSide = side
            seekFeedbackAccumSec = seekStepSec
        }
        seekFeedbackTrigger += 1
    }

    // === Engine 1: Media3 ExoPlayer (LOCAL / STREAM / Jellyfin) ===
    val exoPlayer = remember(request.sourceUri, request.sourceType, request.customHeaders) {
        if (request.sourceType == MediaSourceType.LOCAL || request.sourceType == MediaSourceType.STREAM) {
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            val builder = ExoPlayer.Builder(context)
                .setAudioAttributes(audioAttrs, true)
                .setHandleAudioBecomingNoisy(playerSettings.pauseOnAudioNoisy)
            if (request.customHeaders.isNotEmpty()) {
                val httpFactory = DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)
                    .setDefaultRequestProperties(request.customHeaders)
                val dsFactory = DefaultDataSource.Factory(context, httpFactory)
                builder.setMediaSourceFactory(
                    DefaultMediaSourceFactory(context).setDataSourceFactory(dsFactory)
                )
            }
            builder.build().apply {
                applyJapaneseAudioPreference(playerSettings.preferJapaneseAudio)
                setMediaItem(MediaItem.fromUri(Uri.parse(request.sourceUri)))
                prepare()
                if (request.resumePositionMs > 0L) seekTo(request.resumePositionMs)
                playWhenReady = true
            }
        } else null
    }

    LaunchedEffect(exoPlayer, playerSettings.pauseOnAudioNoisy) {
        exoPlayer?.setHandleAudioBecomingNoisy(playerSettings.pauseOnAudioNoisy)
    }

    LaunchedEffect(exoPlayer, playerSettings.preferJapaneseAudio) {
        exoPlayer?.applyJapaneseAudioPreference(playerSettings.preferJapaneseAudio)
    }

    DisposableEffect(exoPlayer) {
        if (exoPlayer == null) return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                viewModel.onPlayingChanged(isPlaying)
            }

            override fun onTracksChanged(tracks: Tracks) {
                val (audioList, textList) = extractEmbeddedTracks(tracks)
                viewModel.onTracksUpdated(audioList, textList)
            }

            override fun onCues(cueGroup: CueGroup) {
                val text = cueGroup.cues.mapNotNull { it.text?.toString() }.joinToString("\n")
                val hasBitmap = cueGroup.cues.any { it.bitmap != null }
                viewModel.onEmbeddedCueChanged(text, hasBitmap = hasBitmap)
            }
        }
        exoPlayer.addListener(listener)

        // Lê faixas iniciais caso já estejam prontas
        val (initAudio, initText) = extractEmbeddedTracks(exoPlayer.currentTracks)
        if (initAudio.isNotEmpty() || initText.isNotEmpty()) {
            viewModel.onTracksUpdated(initAudio, initText)
        }

        viewModel.onCommandSeek = { ms -> exoPlayer.seekTo(ms) }
        viewModel.onCommandPause = { exoPlayer.pause() }
        viewModel.onCommandPlay = { exoPlayer.play() }
        viewModel.onCommandSpeed = { sp -> exoPlayer.playbackParameters = PlaybackParameters(sp) }
        viewModel.onCommandMute = { muted -> exoPlayer.volume = if (muted) 0f else 1f }
        viewModel.onCommandSelectAudioTrack = { groupIdx, trackIdx ->
            val group = exoPlayer.currentTracks.groups.getOrNull(groupIdx)
            if (group != null && group.type == C.TRACK_TYPE_AUDIO) {
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIdx))
                    .build()
            }
        }
        viewModel.onCommandSelectEmbeddedSubTrack = { groupIdx, trackIdx ->
            val group = exoPlayer.currentTracks.groups.getOrNull(groupIdx)
            if (group != null && group.type == C.TRACK_TYPE_TEXT) {
                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIdx))
                    .build()
            }
        }
        viewModel.onCommandDisableEmbeddedSub = {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }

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
        viewModel.onCommandMute = { /* modo demo não emite áudio */ }
        viewModel.onCommandSelectAudioTrack = null
        viewModel.onCommandSelectEmbeddedSubTrack = null
        viewModel.onCommandDisableEmbeddedSub = null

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

    // Estados atualizados para gestos dentro de pointerInput
    val latestIsLocked by rememberUpdatedState(state.isLocked)
    val latestHasLookup by rememberUpdatedState(state.lookupResponse != null)
    val latestDoubleTapEnabled by rememberUpdatedState(playerSettings.doubleTapSeekEnabled)
    val latestVerticalGesturesEnabled by rememberUpdatedState(playerSettings.verticalGesturesEnabled)
    val latestTriggerSeek by rememberUpdatedState(triggerDoubleTapSeek)
    val edgeGuardPx = with(density) { 48.dp.toPx() }

    val toggleOrientation: () -> Unit = {
        val activity = context.findActivity()
        if (activity != null) {
            if (isLandscape) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                viewModel.showToast("Modo retrato")
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                viewModel.showToast("Modo paisagem")
            }
        }
        bumpInteraction()
    }

    val enterPip: () -> Unit = {
        val activity = context.findActivity()
        if (activity != null) {
            viewModel.setShowControls(false)
            runCatching {
                activity.enterPictureInPictureMode(PictureInPictureParams.Builder().build())
            }.onFailure {
                viewModel.showToast("Picture-in-Picture não disponível neste aparelho")
            }
        }
    }

    val controlsVisible = state.showControls && !state.isLocked && state.lookupResponse == null
    val subtitleOverlayVisible = !playerSettings.subtitlesFollowControls || controlsVisible
    val showNativeBitmapSub = viewModel.isUsingNativeBitmapSubtitle() && subtitleOverlayVisible
    val exoResizeMode = when (state.resizeMode) {
        VideoResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        VideoResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1) Superfície de vídeo
        when (request.sourceType) {
            MediaSourceType.LOCAL, MediaSourceType.STREAM -> {
                if (exoPlayer != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                                resizeMode = exoResizeMode
                                subtitleView?.visibility = if (showNativeBitmapSub) View.VISIBLE else View.GONE
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { pv ->
                            if (pv.resizeMode != exoResizeMode) {
                                pv.resizeMode = exoResizeMode
                            }
                            val targetVis = if (showNativeBitmapSub) View.VISIBLE else View.GONE
                            if (pv.subtitleView?.visibility != targetVis) {
                                pv.subtitleView?.visibility = targetVis
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            MediaSourceType.YOUTUBE -> {
                val videoId = state.youtubeVideoId
                if (videoId != null) {
                    val startSec = if (request.resumePositionMs > 0L) {
                        (request.resumePositionMs / 1000L).toInt()
                    } else {
                        YouTubeUrlUtils.extractStartSeconds(request.sourceUri)
                    }
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                setBackgroundColor(android.graphics.Color.BLACK)
                                this.settings.javaScriptEnabled = true
                                this.settings.domStorageEnabled = true
                                this.settings.mediaPlaybackRequiresUserGesture = false
                                this.settings.cacheMode = WebSettings.LOAD_DEFAULT
                                this.settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                this.settings.useWideViewPort = true
                                this.settings.loadWithOverviewMode = true
                                this.settings.allowContentAccess = true
                                runCatching {
                                    CookieManager.getInstance().setAcceptCookie(true)
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                }
                                webChromeClient = WebChromeClient()
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        req: WebResourceRequest?
                                    ): Boolean {
                                        val host = req?.url?.host?.lowercase().orEmpty()
                                        val allowInline = host.isEmpty() ||
                                            host.endsWith("youtube.com") ||
                                            host.endsWith("youtube-nocookie.com") ||
                                            host.endsWith("googlevideo.com") ||
                                            host.endsWith("ytimg.com") ||
                                            host.endsWith("google.com") ||
                                            host == "com.kotoplay.app"
                                        return !allowInline
                                    }
                                }
                                addJavascriptInterface(
                                    YouTubeBridge(
                                        onReadyCb = { dur ->
                                            post {
                                                viewModel.setYoutubeError(null)
                                                viewModel.onPlaybackTick(startSec * 1000L, dur)
                                            }
                                        },
                                        onStateCb = { ytState ->
                                            post {
                                                if (ytState == 1) viewModel.setYoutubeError(null)
                                                viewModel.onPlayingChanged(ytState == 1)
                                            }
                                        },
                                        onTimeCb = { pos, dur -> post { viewModel.onPlaybackTick(pos, dur) } },
                                        onErrorCb = { code ->
                                            post {
                                                viewModel.onPlayingChanged(false)
                                                viewModel.setYoutubeError(YouTubeUrlUtils.describeError(code))
                                            }
                                        }
                                    ),
                                    "KotoYT"
                                )
                                loadDataWithBaseURL(
                                    YouTubeUrlUtils.APP_EMBED_BASE_URL,
                                    YouTubeUrlUtils.buildEmbedHtml(videoId, startSec),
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
                                viewModel.onCommandMute = { muted ->
                                    post { evaluateJavascript("kotoSetMuted($muted)", null) }
                                }
                                viewModel.onCommandSelectAudioTrack = null
                                viewModel.onCommandSelectEmbeddedSubTrack = null
                                viewModel.onCommandDisableEmbeddedSub = null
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

        // 2) Camada dedicada de gestos:
        //    - Toque simples: alternar controles (ou fechar popup / mostrar cadeado)
        //    - Dois toques: esquerda -10s | centro play/pause | direita +10s
        //    - Arrastar vertical: esquerda brilho | direita volume
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            when {
                                latestIsLocked -> {
                                    showUnlockButton = !showUnlockButton
                                    if (showUnlockButton) unlockHintTrigger++
                                }
                                latestHasLookup -> viewModel.dismissLookup()
                                else -> {
                                    viewModel.toggleControls()
                                    bumpInteraction()
                                }
                            }
                        },
                        onDoubleTap = { offset ->
                            if (!latestIsLocked && !latestHasLookup && latestDoubleTapEnabled) {
                                val width = size.width.toFloat().coerceAtLeast(1f)
                                when {
                                    offset.x < width * 0.40f -> latestTriggerSeek(-1)
                                    offset.x > width * 0.60f -> latestTriggerSeek(1)
                                    else -> {
                                        viewModel.togglePlayPause()
                                        bumpInteraction()
                                    }
                                }
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    var activeMode = 0 // 0 nenhum, 1 brilho, 2 volume
                    var currentValue = 0f
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            // Ignora se desligado nos Ajustes, bloqueado, popup aberto ou bordas do Android
                            val nearEdge = startOffset.y < edgeGuardPx || startOffset.y > size.height - edgeGuardPx
                            if (!latestVerticalGesturesEnabled || latestIsLocked || latestHasLookup || nearEdge) {
                                activeMode = 0
                            } else {
                                if (startOffset.x < size.width / 2f) {
                                    activeMode = 1
                                    val win = context.findActivity()?.window
                                    val raw = win?.attributes?.screenBrightness ?: -1f
                                    currentValue = if (raw in 0f..1f) raw else 0.5f
                                } else {
                                    activeMode = 2
                                    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                    val maxVol = am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
                                    val curVol = am?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVol / 2)
                                    currentValue = curVol.toFloat() / maxVol.toFloat()
                                }
                                gestureDragging = true
                                gestureHudKind = activeMode
                                gestureHudFraction = currentValue
                                gestureHudTrigger += 1
                            }
                        },
                        onVerticalDrag = { _, dragAmount ->
                            if (activeMode != 0) {
                                val sensitivity = (size.height.toFloat() * 0.65f).coerceAtLeast(240f)
                                currentValue = (currentValue - dragAmount / sensitivity).coerceIn(0f, 1f)
                                if (activeMode == 1) {
                                    val win = context.findActivity()?.window
                                    if (win != null) {
                                        val lp = win.attributes
                                        lp.screenBrightness = currentValue.coerceIn(0.01f, 1f)
                                        win.attributes = lp
                                    }
                                } else if (activeMode == 2) {
                                    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                                    if (am != null) {
                                        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        val targetVol = (currentValue * maxVol).roundToInt().coerceIn(0, maxVol)
                                        am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                    }
                                }
                                gestureHudKind = activeMode
                                gestureHudFraction = currentValue
                                gestureHudTrigger += 1
                            }
                        },
                        onDragEnd = {
                            activeMode = 0
                            gestureDragging = false
                            gestureHudTrigger++
                        },
                        onDragCancel = {
                            activeMode = 0
                            gestureDragging = false
                            gestureHudTrigger++
                        }
                    )
                }
        )

        // 3) Feedback animado de Double-Tap (-10s / +10s)
        AnimatedVisibility(
            visible = seekFeedbackSide == -1,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(0.38f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topEnd = 160.dp, bottomEnd = 160.dp))
                    .background(Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.FastRewind,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                    Text(
                        text = "-${seekFeedbackAccumSec}s",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = seekFeedbackSide == 1,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.38f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topStart = 160.dp, bottomStart = 160.dp))
                    .background(Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Default.FastForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(38.dp)
                    )
                    Text(
                        text = "+${seekFeedbackAccumSec}s",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 4) HUD central de Brilho / Volume ao arrastar
        AnimatedVisibility(
            visible = gestureHudKind != 0,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .displayCutoutPadding()
                .padding(top = 56.dp)
        ) {
            Surface(
                color = Color(0xFF0E1118).copy(alpha = 0.88f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .width(196.dp)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val hudIcon = when {
                        gestureHudKind == 1 -> Icons.Default.Brightness6
                        gestureHudFraction <= 0.01f -> Icons.Default.VolumeOff
                        else -> Icons.Default.VolumeUp
                    }
                    Icon(
                        hudIcon,
                        contentDescription = null,
                        tint = if (gestureHudKind == 1) KotoColors.Amber else KotoColors.Vermilion,
                        modifier = Modifier.size(20.dp)
                    )
                    LinearProgressIndicator(
                        progress = { gestureHudFraction.coerceIn(0f, 1f) },
                        color = if (gestureHudKind == 1) KotoColors.Amber else KotoColors.Vermilion,
                        trackColor = Color.White.copy(alpha = 0.2f),
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                    Text(
                        text = "${(gestureHudFraction * 100).roundToInt()}%",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 5) Gradientes sutis quando os controles estão visíveis
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent)
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                            )
                        )
                )
            }
        }

        // 6) Barra superior (título, áudio, legendas, velocidade, transcrição, mais opções)
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .displayCutoutPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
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
                    val activeAudio = state.audioTracks.firstOrNull { it.isSelected }
                    val metaLine = buildString {
                        append(viewModel.activeSubtitleSummary())
                        if (activeAudio != null && state.audioTracks.size > 1) {
                            append(" • ♪ ${activeAudio.language.ifBlank { activeAudio.label }}")
                        }
                    }
                    Text(
                        text = metaLine,
                        color = KotoColors.TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Seletor de faixa de Áudio
                if (state.sourceType == MediaSourceType.LOCAL || state.sourceType == MediaSourceType.STREAM) {
                    IconButton(onClick = {
                        trackDialogInitialTab = 0
                        viewModel.setShowTrackDialog(true)
                        bumpInteraction()
                    }) {
                        Icon(
                            Icons.Default.Audiotrack,
                            contentDescription = "Faixa de áudio",
                            tint = if (state.audioTracks.size > 1) KotoColors.Amber else Color.White
                        )
                    }
                }

                // Seletor de Legendas (embutidas + externas .srt/.ass/.vtt)
                IconButton(onClick = {
                    trackDialogInitialTab = 1
                    viewModel.setShowTrackDialog(true)
                    bumpInteraction()
                }) {
                    Icon(
                        Icons.Default.ClosedCaption,
                        contentDescription = "Legendas",
                        tint = if (state.primarySubDisabled) KotoColors.TextMuted else Color.White
                    )
                }

                // Velocidade
                Box {
                    IconButton(onClick = {
                        showSpeedMenu = true
                        bumpInteraction()
                    }) {
                        if (state.playbackSpeed != 1.0f) {
                            Text(
                                text = "${state.playbackSpeed}x",
                                color = KotoColors.Vermilion,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(Icons.Default.Speed, contentDescription = "Velocidade", tint = Color.White)
                        }
                    }
                    DropdownMenu(
                        expanded = showSpeedMenu,
                        onDismissRequest = { showSpeedMenu = false },
                        containerColor = KotoColors.InkCard
                    ) {
                        listOf(0.5f, 0.75f, 0.85f, 1.0f, 1.15f, 1.25f, 1.5f, 2.0f).forEach { sp ->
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
                                    bumpInteraction()
                                }
                            )
                        }
                    }
                }

                // Transcrição
                IconButton(onClick = {
                    viewModel.setShowTranscript(!state.showTranscript)
                    bumpInteraction()
                }) {
                    Icon(Icons.AutoMirrored.Filled.FormatListBulleted, contentDescription = "Transcrição", tint = Color.White)
                }

                // Mais opções (⋮)
                Box {
                    IconButton(onClick = {
                        showMoreMenu = true
                        bumpInteraction()
                    }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Mais opções", tint = Color.White)
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                        containerColor = KotoColors.InkCard
                    ) {
                        DropdownMenuItem(
                            text = { Text("Importar legenda JP (SRT/ASS/VTT)", color = KotoColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Subtitles, null, tint = KotoColors.Vermilion) },
                            onClick = {
                                showMoreMenu = false
                                primarySubPicker.launch(arrayOf("*/*"))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Importar 2ª legenda (PT/EN)", color = KotoColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Translate, null, tint = KotoColors.Amber) },
                            onClick = {
                                showMoreMenu = false
                                secondarySubPicker.launch(arrayOf("*/*"))
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                val modeName = when (state.secondaryMode) {
                                    SecondarySubMode.VISIBLE -> "Visível"
                                    SecondarySubMode.BLURRED -> "Borrada"
                                    SecondarySubMode.HIDDEN -> "Oculta"
                                }
                                Text("2ª legenda: $modeName", color = KotoColors.TextPrimary)
                            },
                            onClick = {
                                showMoreMenu = false
                                viewModel.cycleSecondaryMode()
                                bumpInteraction()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (playerSettings.useAnkiKnowledge) {
                                        "Cores das palavras do Anki: Ligadas"
                                    } else {
                                        "Cores das palavras do Anki: Desligadas"
                                    },
                                    color = KotoColors.TextPrimary
                                )
                            },
                            leadingIcon = { Icon(Icons.Default.Translate, null, tint = KotoColors.Matcha) },
                            onClick = {
                                showMoreMenu = false
                                viewModel.setAnkiColoringEnabled(!playerSettings.useAnkiKnowledge)
                                bumpInteraction()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (playerSettings.subtitlesFollowControls) {
                                        "Mostrar legendas junto com os controles: Ligado"
                                    } else {
                                        "Mostrar legendas junto com os controles: Desligado"
                                    },
                                    color = KotoColors.TextPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.ClosedCaption, null, tint = KotoColors.Amber)
                            },
                            onClick = {
                                showMoreMenu = false
                                viewModel.toggleSubtitlesFollowControls()
                                bumpInteraction()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (playerSettings.showSubtitleBackground) "Fundo da legenda: Ligado" else "Fundo da legenda: Desligado",
                                    color = KotoColors.TextPrimary
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                viewModel.toggleSubtitleBackground()
                                bumpInteraction()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Contorno da legenda: ${playerSettings.subtitleOutlineMode.label}",
                                    color = KotoColors.TextPrimary
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                viewModel.cycleSubtitleOutline()
                                bumpInteraction()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Sincronia da legenda (offset ms)", color = KotoColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.Timer, null, tint = KotoColors.Matcha) },
                            onClick = {
                                showMoreMenu = false
                                viewModel.setShowOffsetSheet(!state.showOffsetSheet)
                                bumpInteraction()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Proporção: ${state.resizeMode.label}", color = KotoColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.AspectRatio, null, tint = KotoColors.Indigo) },
                            onClick = {
                                showMoreMenu = false
                                viewModel.cycleResizeMode()
                                bumpInteraction()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Girar tela", color = KotoColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.ScreenRotation, null, tint = KotoColors.TextSecondary) },
                            onClick = {
                                showMoreMenu = false
                                toggleOrientation()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Janela flutuante (PiP)", color = KotoColors.TextPrimary) },
                            leadingIcon = { Icon(Icons.Default.PictureInPictureAlt, null, tint = KotoColors.TextSecondary) },
                            onClick = {
                                showMoreMenu = false
                                enterPip()
                            }
                        )
                    }
                }
            }
        }

        // 7) Botões centrais grandes (-Xs | Play/Pause | +Xs) ou aviso de erro do YouTube
        if (state.sourceType == MediaSourceType.YOUTUBE && state.youtubeError != null) {
            Surface(
                color = KotoColors.InkSurface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .widthIn(max = 420.dp)
                    .border(1.dp, KotoColors.Vermilion.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "YouTube indisponível no player",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.youtubeError.orEmpty(),
                        color = KotoColors.TextSecondary,
                        fontSize = 12.5.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val ytId = state.youtubeVideoId
                        if (ytId != null) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.setYoutubeError(null)
                                    ytWebView?.loadDataWithBaseURL(
                                        YouTubeUrlUtils.APP_EMBED_BASE_URL,
                                        YouTubeUrlUtils.buildEmbedHtml(ytId, (state.positionMs / 1000L).toInt()),
                                        "text/html",
                                        "utf-8",
                                        null
                                    )
                                }
                            ) {
                                Text("Tentar novamente", color = KotoColors.TextPrimary, fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(YouTubeUrlUtils.watchUrl(ytId)))
                                        context.startActivity(intent)
                                    }
                                }
                            ) {
                                Text("Abrir no YouTube", color = KotoColors.Vermilion, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible && !state.showTrackDialog && !state.showTranscript && state.youtubeError == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(28.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (playerSettings.showCenterSeekButtons) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.48f))
                            .clickable {
                                triggerDoubleTapSeek(-1)
                                bumpInteraction()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (seekStepSec == 10) {
                            Icon(
                                Icons.Default.Replay10,
                                contentDescription = "Voltar 10 segundos",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        } else {
                            Text(
                                text = "-${seekStepSec}s",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(KotoColors.Vermilion.copy(alpha = 0.94f))
                        .clickable {
                            viewModel.togglePlayPause()
                            bumpInteraction()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }

                if (playerSettings.showCenterSeekButtons) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.48f))
                            .clickable {
                                triggerDoubleTapSeek(1)
                                bumpInteraction()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (seekStepSec == 10) {
                            Icon(
                                Icons.Default.Forward10,
                                contentDescription = "Avançar 10 segundos",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        } else {
                            Text(
                                text = "+${seekStepSec}s",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // 8) Toast flutuante de status
        AnimatedVisibility(
            visible = state.statusMessage != null && gestureHudKind == 0,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .displayCutoutPadding()
                .padding(top = 56.dp)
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

        // 9) Legendas interativas clicáveis (sobe automaticamente quando controles ou popup abrem)
        val currentRawSub = viewModel.currentPrimarySubtitleText()
        val baseMargin = playerSettings.subtitleBottomMarginDp
        val bottomPadding = when {
            state.lookupResponse != null -> if (isLandscape) 224.dp else 390.dp
            controlsVisible -> maxOf(114f, baseMargin + 64f).dp
            else -> baseMargin.dp
        }
        AnimatedVisibility(
            visible = subtitleOverlayVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .displayCutoutPadding()
                .padding(bottom = bottomPadding)
        ) {
            InteractiveSubtitleBar(
                tokens = state.activeTokens,
                tokensMatchText = state.activeTokensText == currentRawSub,
                rawText = currentRawSub,
                secondaryText = state.activeSecondaryText,
                showFurigana = state.showFurigana,
                settings = playerSettings,
                secondaryMode = state.secondaryMode,
                secondaryRevealed = state.secondaryRevealedForCue,
                selectedRange = state.selectedRange,
                ankiStates = state.ankiStates,
                useAnkiColors = playerSettings.useAnkiKnowledge,
                onTokenClick = { token -> viewModel.lookupToken(token) },
                onRevealSecondary = {
                    if (!state.isLocked) viewModel.revealSecondaryCue()
                }
            )
        }

        if (controlsVisible && playerSettings.showEpisodeWordStats && state.episodeStatsReady && state.lookupResponse == null) {
            Text(
                text = "Conhecidas: ${state.episodeStats.known} · Não conhecidas: ${state.episodeStats.notKnown} · ${state.episodeStats.knownPercent}%",
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.TopCenter).displayCutoutPadding().padding(top = 56.dp).background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
        // 10) Barra rápida de Offset (sincronia de legenda em ms)
        AnimatedVisibility(
            visible = state.showOffsetSheet && state.lookupResponse == null && !state.isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .displayCutoutPadding()
                .padding(top = 58.dp, end = 12.dp)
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Offset: ${if (state.subtitleOffsetMs >= 0) "+" else ""}${state.subtitleOffsetMs} ms",
                            color = KotoColors.Amber,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Fechar offset",
                            tint = KotoColors.TextSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { viewModel.setShowOffsetSheet(false) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        TextButton(onClick = { viewModel.adjustOffset(-500); bumpInteraction() }) { Text("-0.5s") }
                        TextButton(onClick = { viewModel.adjustOffset(-100); bumpInteraction() }) { Text("-0.1s") }
                        TextButton(onClick = { viewModel.resetOffset(); bumpInteraction() }) { Text("0") }
                        TextButton(onClick = { viewModel.adjustOffset(100); bumpInteraction() }) { Text("+0.1s") }
                        TextButton(onClick = { viewModel.adjustOffset(500); bumpInteraction() }) { Text("+0.5s") }
                    }
                }
            }
        }

        // 11) Controles inferiores (Seekbar suave + botões de imersão e player básico)
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .displayCutoutPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                val dur = state.durationMs.coerceAtLeast(1L)
                val sliderVal = if (isSeeking) {
                    seekPreviewFraction
                } else {
                    (state.positionMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                }
                val displayPosMs = if (isSeeking) (seekPreviewFraction * dur).toLong() else state.positionMs

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatTimestamp(displayPosMs),
                        color = KotoColors.TextPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = sliderVal,
                        onValueChange = { frac ->
                            isSeeking = true
                            seekPreviewFraction = frac
                            bumpInteraction()
                        },
                        onValueChangeFinished = {
                            val target = (seekPreviewFraction * dur).toLong()
                            viewModel.onCommandSeek?.invoke(target)
                            viewModel.onPlaybackTick(target, state.durationMs, forceRefresh = true)
                            isSeeking = false
                            bumpInteraction()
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
                        text = if (state.showRemainingTime && state.durationMs > 0L) {
                            "-${formatTimestamp((state.durationMs - displayPosMs).coerceAtLeast(0L))}"
                        } else {
                            formatTimestamp(state.durationMs)
                        },
                        color = KotoColors.TextSecondary,
                        fontSize = 11.5.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                viewModel.toggleRemainingTime()
                                bumpInteraction()
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                // Fileira de controles (rolável em telas estreitas)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactIconPill(
                        icon = Icons.Default.Lock,
                        label = "Travar",
                        active = false,
                        onClick = { viewModel.toggleLock() }
                    )
                    IconButton(
                        onClick = { viewModel.jumpRelativeCue(-1); bumpInteraction() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Fala anterior", tint = Color.White)
                    }
                    IconButton(
                        onClick = { viewModel.jumpRelativeCue(0); bumpInteraction() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Default.Replay, contentDescription = "Repetir fala", tint = KotoColors.Amber)
                    }
                    IconButton(
                        onClick = { viewModel.jumpRelativeCue(1); bumpInteraction() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Próxima fala", tint = Color.White)
                    }
                    TogglePill(
                        label = "AutoP",
                        active = state.autoPauseEnabled,
                        onClick = { viewModel.toggleAutoPause(); bumpInteraction() }
                    )
                    IconButton(
                        onClick = { viewModel.toggleLoopCue(); bumpInteraction() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            Icons.Default.Repeat,
                            contentDescription = "Loop da frase",
                            tint = if (state.loopCurrentCue) KotoColors.Matcha else Color.White.copy(alpha = 0.78f)
                        )
                    }
                    TogglePill(
                        label = "ふり",
                        active = state.showFurigana,
                        onClick = { viewModel.toggleFurigana(); bumpInteraction() }
                    )
                    IconButton(
                        onClick = { viewModel.toggleMute(); bumpInteraction() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (state.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                            contentDescription = "Silenciar",
                            tint = if (state.isMuted) KotoColors.Vermilion else Color.White.copy(alpha = 0.85f)
                        )
                    }
                    CompactIconPill(
                        icon = Icons.Default.AspectRatio,
                        label = state.resizeMode.label,
                        active = state.resizeMode != VideoResizeMode.FIT,
                        onClick = { viewModel.cycleResizeMode(); bumpInteraction() }
                    )
                    CompactIconPill(
                        icon = Icons.Default.ScreenRotation,
                        label = "Girar",
                        active = false,
                        onClick = toggleOrientation
                    )
                }
            }
        }

        // 12) Botão discreto para desbloquear tela quando travada
        AnimatedVisibility(
            visible = state.isLocked && showUnlockButton,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .displayCutoutPadding()
                .padding(20.dp)
        ) {
            Surface(
                color = Color(0xFF0E1118).copy(alpha = 0.90f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .border(1.dp, KotoColors.Vermilion.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
                    .clickable {
                        viewModel.toggleLock()
                        bumpInteraction()
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.LockOpen,
                        contentDescription = "Desbloquear",
                        tint = KotoColors.Vermilion,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Desbloquear",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 13) Popup do Dicionário Yomitan (estilo jidoujisho)
        AnimatedVisibility(
            visible = state.lookupResponse != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .displayCutoutPadding()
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
                    onDismiss = { viewModel.dismissLookup() },
                    modifier = if (isLandscape) Modifier.heightIn(max = 216.dp) else Modifier
                )
            }
        }

        // 14) Gaveta lateral de transcrição
        AnimatedVisibility(
            visible = state.showTranscript,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .displayCutoutPadding()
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

        // 15) Painel modal de seleção de faixas de Áudio e Legendas (embutidas + externas)
        AnimatedVisibility(
            visible = state.showTrackDialog,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            TrackSelectorOverlay(
                initialTab = trackDialogInitialTab,
                sourceType = state.sourceType,
                audioTracks = state.audioTracks,
                embeddedSubTracks = state.embeddedSubTracks,
                externalSubChoices = state.externalSubChoices,
                activeExternalSubUri = state.activeExternalSubUri,
                externalPrimary = state.primaryTrack,
                externalSecondary = state.secondaryTrack,
                useEmbeddedPrimary = state.useEmbeddedPrimarySub,
                primaryDisabled = state.primarySubDisabled,
                secondaryMode = state.secondaryMode,
                onSelectAudio = {
                    viewModel.selectAudioTrack(it)
                    viewModel.setShowTrackDialog(false)
                    bumpInteraction()
                },
                onSelectEmbeddedSub = {
                    viewModel.selectEmbeddedSubtitleTrack(it)
                    viewModel.setShowTrackDialog(false)
                    bumpInteraction()
                },
                onSelectExternalSubHint = {
                    viewModel.selectExternalSubHint(it)
                    viewModel.setShowTrackDialog(false)
                    bumpInteraction()
                },
                onSelectExternalPrimary = {
                    viewModel.selectExternalPrimarySubtitle()
                    viewModel.setShowTrackDialog(false)
                    bumpInteraction()
                },
                onDisablePrimarySub = {
                    viewModel.disablePrimarySubtitle()
                    viewModel.setShowTrackDialog(false)
                    bumpInteraction()
                },
                onImportPrimarySub = {
                    viewModel.setShowTrackDialog(false)
                    primarySubPicker.launch(arrayOf("*/*"))
                },
                onImportSecondarySub = {
                    viewModel.setShowTrackDialog(false)
                    secondarySubPicker.launch(arrayOf("*/*"))
                },
                onClearSecondarySub = {
                    viewModel.clearSecondarySubtitle()
                },
                onCycleSecondaryMode = {
                    viewModel.cycleSecondaryMode()
                },
                onDismiss = {
                    viewModel.setShowTrackDialog(false)
                    bumpInteraction()
                }
            )
        }
    }
}

@Composable
private fun TrackSelectorOverlay(
    initialTab: Int,
    sourceType: MediaSourceType,
    audioTracks: List<EmbeddedTrackOption>,
    embeddedSubTracks: List<EmbeddedTrackOption>,
    externalSubChoices: List<ExternalSubHint>,
    activeExternalSubUri: String?,
    externalPrimary: SubtitleTrackData?,
    externalSecondary: SubtitleTrackData?,
    useEmbeddedPrimary: Boolean,
    primaryDisabled: Boolean,
    secondaryMode: SecondarySubMode,
    onSelectAudio: (EmbeddedTrackOption) -> Unit,
    onSelectEmbeddedSub: (EmbeddedTrackOption) -> Unit,
    onSelectExternalSubHint: (ExternalSubHint) -> Unit,
    onSelectExternalPrimary: () -> Unit,
    onDisablePrimarySub: () -> Unit,
    onImportPrimarySub: () -> Unit,
    onImportSecondarySub: () -> Unit,
    onClearSecondarySub: () -> Unit,
    onCycleSecondaryMode: () -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .displayCutoutPadding()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = KotoColors.InkSurface,
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 500.dp)
                .heightIn(max = 430.dp)
                .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(18.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { /* consome clique interno */ }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Cabeçalho + abas
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(KotoColors.InkCard)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Áudio e Legendas",
                        color = KotoColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Fechar", tint = KotoColors.TextSecondary)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TrackTabButton(
                        icon = Icons.Default.Audiotrack,
                        label = "Áudio (${audioTracks.size})",
                        selected = activeTab == 0,
                        onClick = { activeTab = 0 },
                        modifier = Modifier.weight(1f)
                    )
                    val totalSubs = embeddedSubTracks.size + (if (externalPrimary != null) 1 else 0)
                    TrackTabButton(
                        icon = Icons.Default.ClosedCaption,
                        label = "Legendas ($totalSubs)",
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider(color = KotoColors.InkBorder, thickness = 0.8.dp)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeTab == 0) {
                        if (sourceType == MediaSourceType.YOUTUBE || sourceType == MediaSourceType.DEMO) {
                            Text(
                                text = if (sourceType == MediaSourceType.YOUTUBE) {
                                    "A troca de faixa de áudio só está disponível para vídeos locais (MKV/MP4) e streams diretos (HLS/DASH)."
                                } else {
                                    "O modo Demo offline não possui faixa de áudio. Abra um vídeo local (.mkv/.mp4) para trocar o idioma do áudio."
                                },
                                color = KotoColors.TextSecondary,
                                fontSize = 13.sp
                            )
                        } else if (audioTracks.isEmpty()) {
                            Text(
                                text = "Nenhuma faixa de áudio detectada neste arquivo.",
                                color = KotoColors.TextSecondary,
                                fontSize = 13.sp
                            )
                        } else {
                            audioTracks.forEach { track ->
                                TrackOptionRow(
                                    title = track.label,
                                    subtitle = buildString {
                                        if (track.details.isNotBlank()) append(track.details)
                                        if (!track.isSupported) {
                                            if (isNotEmpty()) append(" • ")
                                            append("codec não suportado")
                                        }
                                    },
                                    selected = track.isSelected,
                                    enabled = track.isSupported,
                                    onClick = { onSelectAudio(track) }
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "LEGENDA PRINCIPAL (INTERATIVA)",
                            color = KotoColors.Amber,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )

                        TrackOptionRow(
                            title = "Desativada",
                            subtitle = "Não exibir legenda principal",
                            selected = primaryDisabled,
                            enabled = true,
                            onClick = onDisablePrimarySub
                        )

                        if (externalPrimary != null) {
                            TrackOptionRow(
                                title = externalPrimary.name,
                                subtitle = "Arquivo externo (${externalPrimary.format.name}) • ${externalPrimary.cues.size} falas • clicável",
                                selected = !primaryDisabled && !useEmbeddedPrimary,
                                enabled = true,
                                onClick = onSelectExternalPrimary
                            )
                        }

                        if (externalSubChoices.isNotEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "LEGENDAS DO SERVIDOR / APP EXTERNO",
                                color = KotoColors.TextMuted,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                            externalSubChoices.forEach { hint ->
                                val isCurrent = !primaryDisabled && !useEmbeddedPrimary && activeExternalSubUri == hint.uri
                                TrackOptionRow(
                                    title = hint.name,
                                    subtitle = if (isCurrent) "Carregada • clicável" else "Baixar e ativar legenda clicável",
                                    selected = isCurrent,
                                    enabled = true,
                                    onClick = { onSelectExternalSubHint(hint) }
                                )
                            }
                        }

                        if (embeddedSubTracks.isNotEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "FAIXAS EMBUTIDAS NO VÍDEO",
                                color = KotoColors.TextMuted,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            )
                            val showingEmbedded = !primaryDisabled && (externalPrimary == null || useEmbeddedPrimary)
                            embeddedSubTracks.forEach { track ->
                                TrackOptionRow(
                                    title = track.label,
                                    subtitle = buildString {
                                        if (track.details.isNotBlank()) append(track.details)
                                        if (isNotEmpty()) append(" • ")
                                        append(if (track.isImageSubtitle) "imagem (não clicável)" else "texto clicável")
                                        if (!track.isSupported) append(" • não suportada")
                                    },
                                    selected = showingEmbedded && track.isSelected,
                                    enabled = track.isSupported,
                                    onClick = { onSelectEmbeddedSub(track) }
                                )
                            }
                        } else if (sourceType == MediaSourceType.LOCAL || sourceType == MediaSourceType.STREAM) {
                            Text(
                                text = "Este vídeo não tem faixas de legenda embutidas. Você pode importar um arquivo abaixo.",
                                color = KotoColors.TextMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }

                        OutlinedButton(
                            onClick = onImportPrimarySub,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Subtitles, null, tint = KotoColors.Vermilion, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Importar legenda JP (.srt / .ass / .vtt)", color = KotoColors.TextPrimary, fontSize = 13.sp)
                        }

                        Spacer(Modifier.height(6.dp))
                        HorizontalDivider(color = KotoColors.InkBorder, thickness = 0.8.dp)
                        Spacer(Modifier.height(2.dp))

                        Text(
                            text = "2ª LEGENDA (TRADUÇÃO PT / EN)",
                            color = KotoColors.Amber,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )

                        if (externalSecondary != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(KotoColors.InkCard)
                                    .border(1.dp, KotoColors.InkBorder, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = externalSecondary.name,
                                        color = KotoColors.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val modeLabel = when (secondaryMode) {
                                        SecondarySubMode.VISIBLE -> "Visível"
                                        SecondarySubMode.BLURRED -> "Borrada (toque p/ revelar)"
                                        SecondarySubMode.HIDDEN -> "Oculta"
                                    }
                                    Text(
                                        text = "${externalSecondary.cues.size} falas • Modo: $modeLabel",
                                        color = KotoColors.TextSecondary,
                                        fontSize = 11.5.sp
                                    )
                                }
                                TextButton(onClick = onCycleSecondaryMode) {
                                    Text("Modo", color = KotoColors.Amber, fontSize = 12.sp)
                                }
                                IconButton(onClick = onClearSecondarySub, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remover", tint = KotoColors.TextMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onImportSecondarySub,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Translate, null, tint = KotoColors.Amber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (externalSecondary != null) "Trocar 2ª legenda (.srt / .ass / .vtt)" else "Importar 2ª legenda (.srt / .ass / .vtt)",
                                color = KotoColors.TextPrimary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackTabButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) KotoColors.Vermilion else KotoColors.InkCard)
            .border(1.dp, if (selected) KotoColors.Vermilion else KotoColors.InkBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) Color.White else KotoColors.TextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = if (selected) Color.White else KotoColors.TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun TrackOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) KotoColors.VermilionDim else KotoColors.InkCard)
            .border(
                1.dp,
                if (selected) KotoColors.Vermilion else KotoColors.InkBorder,
                RoundedCornerShape(10.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = when {
                    !enabled -> KotoColors.TextMuted
                    selected -> Color.White
                    else -> KotoColors.TextPrimary
                },
                fontSize = 13.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = if (selected) Color(0xFFFFD4D2) else KotoColors.TextSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Default.Check,
                contentDescription = "Selecionada",
                tint = KotoColors.Vermilion,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TogglePill(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) KotoColors.Vermilion.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (active) KotoColors.Vermilion else Color.White.copy(alpha = 0.88f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun CompactIconPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) KotoColors.Amber.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (active) KotoColors.Amber else Color.White.copy(alpha = 0.88f),
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            color = if (active) KotoColors.Amber else Color.White.copy(alpha = 0.88f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun DemoSceneBackdrop(positionMs: Long) {
    val sec = (positionMs / 1000L).toInt()
    val (sceneTitle, sceneSub, colors) = when {
        sec < 18 -> Triple(
            "第一幕 • 東京駅（夕暮れ）",
            "Estação de trem ao pôr do sol — toque 2x nas laterais p/ ±10s!",
            listOf(Color(0xFF1F1638), Color(0xFF6B2D5C), Color(0xFFD96B43), Color(0xFF1A1423))
        )
        sec < 36 -> Triple(
            "第二幕 • 渋谷の雨",
            "Rua chuvosa em Shibuya — teste verbos conjugados como 降ってきた",
            listOf(Color(0xFF0A1026), Color(0xFF132A4F), Color(0xFF2B1B4D), Color(0xFF090D16))
        )
        sec < 50 -> Triple(
            "第三幕 • 京都の喫茶店",
            "Café tranquilo em Kyoto — arraste na esq. (brilho) ou dir. (volume)",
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

@OptIn(UnstableApi::class)
private fun ExoPlayer.applyJapaneseAudioPreference(enabled: Boolean) {
    trackSelectionParameters = trackSelectionParameters.buildUpon()
        .setPreferredAudioLanguage(if (enabled) "ja" else null)
        .build()
}

@OptIn(UnstableApi::class)
private fun extractEmbeddedTracks(tracks: Tracks): Pair<List<EmbeddedTrackOption>, List<EmbeddedTrackOption>> {
    val audio = mutableListOf<EmbeddedTrackOption>()
    val text = mutableListOf<EmbeddedTrackOption>()
    val ptBr = Locale("pt", "BR")

    tracks.groups.forEachIndexed { groupIdx, group ->
        when (group.type) {
            C.TRACK_TYPE_AUDIO -> {
                for (i in 0 until group.length) {
                    val fmt = group.getTrackFormat(i)
                    val langDisplay = formatLanguageName(fmt.language, ptBr)
                    val rawLabel = fmt.label?.trim().orEmpty()
                    val title = when {
                        rawLabel.isNotEmpty() && langDisplay.isNotEmpty() &&
                            !rawLabel.contains(langDisplay, ignoreCase = true) -> "$langDisplay — $rawLabel"
                        rawLabel.isNotEmpty() -> rawLabel
                        langDisplay.isNotEmpty() -> "$langDisplay (Áudio ${audio.size + 1})"
                        else -> "Faixa de áudio ${audio.size + 1}"
                    }
                    val details = buildAudioDetails(fmt)
                    audio.add(
                        EmbeddedTrackOption(
                            groupIndex = groupIdx,
                            trackIndex = i,
                            label = title,
                            language = langDisplay.ifBlank { fmt.language.orEmpty() },
                            details = details,
                            isSelected = group.isTrackSelected(i),
                            isSupported = group.isTrackSupported(i)
                        )
                    )
                }
            }
            C.TRACK_TYPE_TEXT -> {
                for (i in 0 until group.length) {
                    val fmt = group.getTrackFormat(i)
                    val langDisplay = formatLanguageName(fmt.language, ptBr)
                    val rawLabel = fmt.label?.trim().orEmpty()
                    val title = when {
                        rawLabel.isNotEmpty() && langDisplay.isNotEmpty() &&
                            !rawLabel.contains(langDisplay, ignoreCase = true) -> "$langDisplay — $rawLabel"
                        rawLabel.isNotEmpty() -> rawLabel
                        langDisplay.isNotEmpty() -> "$langDisplay (Legenda ${text.size + 1})"
                        else -> "Legenda ${text.size + 1}"
                    }
                    val mime = (fmt.sampleMimeType ?: fmt.containerMimeType).orEmpty().lowercase()
                    val isImg = mime.contains("pgs") || mime.contains("vobsub") || mime.contains("dvbsubs")
                    val codecLabel = when {
                        mime.contains("subrip") -> "SRT"
                        mime.contains("x-ssa") || mime.contains("ass") -> "ASS/SSA"
                        mime.contains("vtt") -> "WebVTT"
                        mime.contains("ttml") -> "TTML"
                        mime.contains("tx3g") -> "TX3G"
                        mime.contains("pgs") -> "PGS"
                        mime.contains("vobsub") -> "VobSub"
                        mime.contains("dvbsubs") -> "DVB"
                        mime.contains("cea-608") || mime.contains("cea-708") -> "CC"
                        else -> fmt.codecs?.uppercase().orEmpty()
                    }
                    text.add(
                        EmbeddedTrackOption(
                            groupIndex = groupIdx,
                            trackIndex = i,
                            label = title,
                            language = langDisplay.ifBlank { fmt.language.orEmpty() },
                            details = codecLabel,
                            isSelected = group.isTrackSelected(i),
                            isSupported = group.isTrackSupported(i),
                            isImageSubtitle = isImg
                        )
                    )
                }
            }
        }
    }
    return audio to text
}

private fun formatLanguageName(code: String?, displayLocale: Locale): String {
    if (code.isNullOrBlank() || code.equals("und", ignoreCase = true)) return ""
    val normalized = when (code.lowercase()) {
        "jpn" -> "ja"
        "por" -> "pt"
        "eng" -> "en"
        "spa" -> "es"
        "fra", "fre" -> "fr"
        "deu", "ger" -> "de"
        "ita" -> "it"
        "kor" -> "ko"
        "zho", "chi" -> "zh"
        "rus" -> "ru"
        else -> code
    }
    val loc = Locale.forLanguageTag(normalized)
    val name = loc.getDisplayLanguage(displayLocale)
    return if (name.isBlank() || name.equals("und", ignoreCase = true)) {
        code.uppercase()
    } else {
        name.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(displayLocale) else ch.toString() }
    }
}

@OptIn(UnstableApi::class)
private fun buildAudioDetails(fmt: Format): String {
    val parts = mutableListOf<String>()
    val mime = fmt.sampleMimeType.orEmpty().lowercase()
    val codec = when {
        mime.contains("mp4a") || mime.contains("aac") -> "AAC"
        mime.contains("eac3") -> "E-AC-3"
        mime.contains("ac3") -> "AC-3"
        mime.contains("opus") -> "Opus"
        mime.contains("vorbis") -> "Vorbis"
        mime.contains("flac") -> "FLAC"
        mime.contains("mpeg") -> "MP3"
        mime.contains("vnd.dts") || mime.contains("dts") -> "DTS"
        mime.contains("truehd") -> "TrueHD"
        mime.contains("raw") -> "PCM"
        else -> fmt.codecs?.substringBefore('.')?.uppercase().orEmpty()
    }
    if (codec.isNotBlank()) parts.add(codec)
    val ch = when (fmt.channelCount) {
        1 -> "Mono"
        2 -> "2.0"
        6 -> "5.1"
        8 -> "7.1"
        else -> if (fmt.channelCount > 0) "${fmt.channelCount}ch" else ""
    }
    if (ch.isNotBlank()) parts.add(ch)
    if (fmt.bitrate > 0) {
        parts.add("${fmt.bitrate / 1000} kbps")
    }
    return parts.joinToString(" • ")
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private class YouTubeBridge(
    private val onReadyCb: (Long) -> Unit,
    private val onStateCb: (Int) -> Unit,
    private val onTimeCb: (Long, Long) -> Unit,
    private val onErrorCb: (Int) -> Unit
) {
    @JavascriptInterface
    fun onReady(durationMs: Long) = onReadyCb(durationMs)

    @JavascriptInterface
    fun onStateChange(ytState: Int) = onStateCb(ytState)

    @JavascriptInterface
    fun onTimeUpdate(posMs: Long, durMs: Long) = onTimeCb(posMs, durMs)

    @JavascriptInterface
    fun onError(code: Int) = onErrorCb(code)

    @JavascriptInterface
    fun onAutoplayBlocked() {
        // Mantém botão de Play visível caso o WebView exija um toque manual
    }
}
