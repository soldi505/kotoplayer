package com.kotoplay.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kotoplay.app.domain.japanese.YouTubeUrlUtils
import com.kotoplay.app.ui.navigation.KotoRootApp
import com.kotoplay.app.ui.player.MediaLaunchRequest
import com.kotoplay.app.ui.player.MediaSourceType
import com.kotoplay.app.ui.theme.KotoPlayTheme

class MainActivity : ComponentActivity() {

    private var externalLaunchRequest by mutableStateOf<MediaLaunchRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            KotoPlayTheme {
                KotoRootApp(
                    initialLaunch = externalLaunchRequest,
                    onConsumeInitialLaunch = { externalLaunchRequest = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = intent.data ?: return
                val raw = uri.toString()
                val type = when {
                    YouTubeUrlUtils.isYouTubeUrl(raw) -> MediaSourceType.YOUTUBE
                    raw.startsWith("http://") || raw.startsWith("https://") -> MediaSourceType.STREAM
                    else -> MediaSourceType.LOCAL
                }
                externalLaunchRequest = MediaLaunchRequest(
                    title = uri.lastPathSegment?.substringAfterLast('/') ?: "Vídeo externo",
                    sourceUri = raw,
                    sourceType = type
                )
            }
            Intent.ACTION_SEND -> {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim() ?: return
                val url = Regex("""https?://\S+""").find(shared)?.value ?: shared
                val isYt = YouTubeUrlUtils.isYouTubeUrl(url)
                externalLaunchRequest = MediaLaunchRequest(
                    title = if (isYt) "YouTube (${YouTubeUrlUtils.extractVideoId(url)})" else "Link compartilhado",
                    sourceUri = url,
                    sourceType = if (isYt) MediaSourceType.YOUTUBE else MediaSourceType.STREAM
                )
            }
        }
    }
}
