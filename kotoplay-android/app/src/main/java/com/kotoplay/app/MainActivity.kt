package com.kotoplay.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kotoplay.app.domain.japanese.YouTubeUrlUtils
import com.kotoplay.app.ui.navigation.KotoRootApp
import com.kotoplay.app.ui.player.ExternalSubHint
import com.kotoplay.app.ui.player.MediaLaunchRequest
import com.kotoplay.app.ui.player.MediaSourceType
import com.kotoplay.app.ui.theme.KotoPlayTheme

class MainActivity : ComponentActivity() {

    private var externalLaunchRequest by mutableStateOf<MediaLaunchRequest?>(null)
    private var shouldReturnExternalResult by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            KotoPlayTheme {
                KotoRootApp(
                    initialLaunch = externalLaunchRequest,
                    onConsumeInitialLaunch = { posMs, durMs ->
                        val finishExternal = shouldReturnExternalResult
                        externalLaunchRequest = null
                        shouldReturnExternalResult = false
                        if (finishExternal) {
                            finishWithPlaybackResult(posMs, durMs)
                        }
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    @Suppress("DEPRECATION")
    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                val raw = uri.toString()
                val type = when {
                    YouTubeUrlUtils.isYouTubeUrl(raw) -> MediaSourceType.YOUTUBE
                    raw.startsWith("http://", ignoreCase = true) ||
                        raw.startsWith("https://", ignoreCase = true) ||
                        raw.startsWith("rtsp://", ignoreCase = true) ||
                        raw.startsWith("rtmp://", ignoreCase = true) -> MediaSourceType.STREAM
                    else -> MediaSourceType.LOCAL
                }

                // Suporte completo aos extras de player externo (Jellyfin, MX Player, MPV, VLC)
                val extraTitle = intent.getStringExtra("title")
                    ?: intent.getStringExtra(Intent.EXTRA_TITLE)
                val fallbackTitle = uri.lastPathSegment
                    ?.substringAfterLast('/')
                    ?.substringBefore('?')
                    ?.takeIf { it.isNotBlank() }
                    ?: "Vídeo externo"

                val resumeMs = extractStartPositionMs(intent)
                val (subChoices, enabledSubUri) = extractExternalSubtitles(intent)
                val headers = extractHeaders(intent)
                val returnRes = intent.getBooleanExtra("return_result", false)

                shouldReturnExternalResult = returnRes
                externalLaunchRequest = MediaLaunchRequest(
                    title = extraTitle?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                    sourceUri = raw,
                    sourceType = type,
                    primarySubUri = enabledSubUri,
                    resumePositionMs = resumeMs,
                    externalSubtitleChoices = subChoices,
                    customHeaders = headers,
                    returnResult = returnRes
                )
            }
            Intent.ACTION_SEND -> {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim() ?: return
                val url = Regex("""https?://\S+""").find(shared)?.value ?: shared
                val ytId = YouTubeUrlUtils.extractVideoId(url)
                val isYt = ytId != null
                val startMs = if (isYt) YouTubeUrlUtils.extractStartSeconds(url) * 1000L else 0L
                shouldReturnExternalResult = false
                externalLaunchRequest = MediaLaunchRequest(
                    title = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() }
                        ?: if (isYt) "YouTube ($ytId)" else "Link compartilhado",
                    sourceUri = url,
                    sourceType = if (isYt) MediaSourceType.YOUTUBE else MediaSourceType.STREAM,
                    resumePositionMs = startMs
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractStartPositionMs(intent: Intent): Long {
        val extras = intent.extras ?: return 0L
        val rawPos = extras.get("position") ?: extras.get("extra_position") ?: extras.get("startfrom")
        return when (rawPos) {
            is Int -> rawPos.toLong().coerceAtLeast(0L)
            is Long -> rawPos.coerceAtLeast(0L)
            else -> 0L
        }
    }

    @Suppress("DEPRECATION")
    private fun extractExternalSubtitles(intent: Intent): Pair<List<ExternalSubHint>, String?> {
        val rawSubs = intent.getParcelableArrayExtra("subs")
        val subNames = intent.getStringArrayExtra("subs.name")
        val subFilenames = intent.getStringArrayExtra("subs.filename")
        val rawEnabled = intent.getParcelableArrayExtra("subs.enable")
        val vlcSub = intent.getStringExtra("subtitles_location")?.takeIf { it.isNotBlank() }

        val choices = mutableListOf<ExternalSubHint>()
        if (rawSubs != null) {
            rawSubs.forEachIndexed { idx, item ->
                val subUri = item as? Uri ?: return@forEachIndexed
                val uriStr = subUri.toString()
                val label = subNames?.getOrNull(idx)?.takeIf { it.isNotBlank() }
                    ?: subFilenames?.getOrNull(idx)?.takeIf { it.isNotBlank() }
                    ?: subUri.lastPathSegment?.substringAfterLast('/')?.substringBefore('?')
                    ?: "Legenda ${idx + 1}"
                choices.add(ExternalSubHint(uri = uriStr, name = label))
            }
        }

        val enabledUri = (rawEnabled?.firstOrNull() as? Uri)?.toString()
            ?: vlcSub

        if (vlcSub != null && choices.none { it.uri == vlcSub }) {
            choices.add(0, ExternalSubHint(uri = vlcSub, name = "Legenda selecionada"))
        }

        return choices to enabledUri
    }

    private fun extractHeaders(intent: Intent): Map<String, String> {
        val arr = intent.getStringArrayExtra("headers") ?: return emptyMap()
        val map = linkedMapOf<String, String>()
        var i = 0
        while (i + 1 < arr.size) {
            val k = arr[i]
            val v = arr[i + 1]
            if (!k.isNullOrBlank() && v != null) {
                map[k] = v
            }
            i += 2
        }
        return map
    }

    private fun finishWithPlaybackResult(positionMs: Long, durationMs: Long) {
        val completed = durationMs > 0L && positionMs >= (durationMs * 0.96).toLong()
        val resultIntent = Intent("com.mxtech.intent.result.VIEW").apply {
            putExtra("position", positionMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            putExtra("duration", durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
            putExtra("extra_position", positionMs)
            putExtra("extra_duration", durationMs)
            putExtra("end_by", if (completed) "playback_completion" else "user")
        }
        setResult(Activity.RESULT_OK, resultIntent)
        finish()
    }
}
