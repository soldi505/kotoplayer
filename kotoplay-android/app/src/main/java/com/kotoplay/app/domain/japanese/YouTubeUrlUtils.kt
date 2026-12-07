package com.kotoplay.app.domain.japanese

object YouTubeUrlUtils {

    /**
     * Identidade HTTP Referer / Origin exigida pelo YouTube IFrame Player API
     * em WebViews Android (evita Erro 153 — "Video player configuration error").
     */
    const val APP_EMBED_ORIGIN = "https://com.kotoplay.app"
    const val APP_EMBED_BASE_URL = "https://com.kotoplay.app/"

    private val PATTERNS = listOf(
        Regex("""(?:youtube(?:-nocookie)?\.com/watch\?(?:[^#\s]*&)?v=)([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE),
        Regex("""(?:youtu\.be/)([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE),
        Regex("""(?:youtube(?:-nocookie)?\.com/shorts/)([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE),
        Regex("""(?:youtube(?:-nocookie)?\.com/embed/)([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE),
        Regex("""(?:youtube(?:-nocookie)?\.com/live/)([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE),
        Regex("""(?:youtube(?:-nocookie)?\.com/v/)([A-Za-z0-9_-]{11})""", RegexOption.IGNORE_CASE)
    )

    private val BARE_ID_REGEX = Regex("""^[A-Za-z0-9_-]{11}$""")
    private val TIME_PARAM_REGEX = Regex("""[?&#](?:t|start)=([0-9hms]+)""", RegexOption.IGNORE_CASE)
    private val HMS_REGEX = Regex("""^(?:(\d+)h)?(?:(\d+)m)?(?:(\d+)s?)?$""", RegexOption.IGNORE_CASE)

    fun extractVideoId(input: String): String? {
        val trimmed = input.trim()
        if (BARE_ID_REGEX.matches(trimmed)) return trimmed
        for (regex in PATTERNS) {
            val match = regex.find(trimmed)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    fun isYouTubeUrl(url: String): Boolean = extractVideoId(url) != null

    fun extractStartSeconds(url: String): Int {
        val raw = TIME_PARAM_REGEX.find(url)?.groupValues?.getOrNull(1) ?: return 0
        raw.toIntOrNull()?.let { return it.coerceAtLeast(0) }
        val m = HMS_REGEX.matchEntire(raw) ?: return 0
        val h = m.groupValues[1].toIntOrNull() ?: 0
        val min = m.groupValues[2].toIntOrNull() ?: 0
        val sec = m.groupValues[3].toIntOrNull() ?: 0
        return (h * 3600 + min * 60 + sec).coerceAtLeast(0)
    }

    fun watchUrl(videoId: String): String = "https://www.youtube.com/watch?v=$videoId"

    fun describeError(code: Int): String = when (code) {
        2 -> "Link ou ID do vídeo do YouTube inválido (erro 2)."
        5 -> "Erro no reprodutor HTML5 do WebView (erro 5)."
        100 -> "Vídeo não encontrado ou privado no YouTube (erro 100)."
        101, 150 -> "O dono deste vídeo bloqueou a reprodução fora do app YouTube (erro $code)."
        153 -> "O YouTube recusou a identificação do player (erro 153). Tente atualizar o Android System WebView."
        else -> "Não foi possível reproduzir este vídeo do YouTube (erro $code)."
    }

    /**
     * Gera o HTML embarcado usando <iframe> explícito com referrerpolicy e origin
     * no padrão oficial do YouTube IFrame API (com.kotoplay.app) para evitar Error 153,
     * conectado à ponte JS -> Android (`KotoYT`) para sincronizar legendas clicáveis.
     */
    fun buildEmbedHtml(videoId: String, startSeconds: Int = 0): String {
        val safeStart = startSeconds.coerceAtLeast(0)
        val encodedOrigin = "https%3A%2F%2Fcom.kotoplay.app"
        val embedSrc = buildString {
            append("https://www.youtube.com/embed/")
            append(videoId)
            append("?enablejsapi=1")
            append("&playsinline=1")
            append("&autoplay=1")
            append("&controls=0")
            append("&rel=0")
            append("&fs=0")
            append("&cc_load_policy=0")
            append("&iv_load_policy=3")
            if (safeStart > 0) append("&start=").append(safeStart)
            append("&origin=").append(encodedOrigin)
            append("&widget_referrer=").append(encodedOrigin)
        }

        return """
            <!DOCTYPE html>
            <html>
            <head>
              <meta charset="utf-8"/>
              <meta name="referrer" content="strict-origin-when-cross-origin"/>
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
              <style>
                html, body {
                  margin: 0;
                  padding: 0;
                  width: 100%;
                  height: 100%;
                  background: #000;
                  overflow: hidden;
                }
                #player {
                  position: fixed;
                  top: 0;
                  left: 0;
                  width: 100%;
                  height: 100%;
                  border: 0;
                }
              </style>
            </head>
            <body>
              <iframe
                id="player"
                src="$embedSrc"
                frameborder="0"
                referrerpolicy="strict-origin-when-cross-origin"
                allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
                allowfullscreen>
              </iframe>
              <script>
                var ytPlayer = null;
                var ytReady = false;
                var ticker = null;
                var pendingCmds = [];

                function runOrQueue(fn) {
                  if (ytReady && ytPlayer) {
                    try { fn(ytPlayer); } catch (err) {}
                  } else {
                    pendingCmds.push(fn);
                  }
                }

                function onYouTubeIframeAPIReady() {
                  ytPlayer = new YT.Player('player', {
                    events: {
                      onReady: function(e) {
                        ytReady = true;
                        while (pendingCmds.length > 0) {
                          var fn = pendingCmds.shift();
                          try { fn(ytPlayer); } catch (err) {}
                        }
                        if (window.KotoYT) {
                          var d = Math.floor((ytPlayer.getDuration ? (ytPlayer.getDuration() || 0) : 0) * 1000);
                          window.KotoYT.onReady(d);
                        }
                        try { ytPlayer.playVideo(); } catch (err) {}
                        startTicker();
                      },
                      onStateChange: function(e) {
                        if (window.KotoYT) {
                          window.KotoYT.onStateChange(e.data);
                        }
                      },
                      onError: function(e) {
                        if (window.KotoYT) {
                          window.KotoYT.onError(e.data);
                        }
                      },
                      onAutoplayBlocked: function() {
                        if (window.KotoYT && window.KotoYT.onStateChange) {
                          window.KotoYT.onStateChange(2);
                        }
                      }
                    }
                  });
                }

                function startTicker() {
                  if (ticker) clearInterval(ticker);
                  ticker = setInterval(function() {
                    if (ytPlayer && ytPlayer.getCurrentTime && window.KotoYT) {
                      var pos = Math.floor((ytPlayer.getCurrentTime() || 0) * 1000);
                      var dur = Math.floor((ytPlayer.getDuration ? (ytPlayer.getDuration() || 0) : 0) * 1000);
                      window.KotoYT.onTimeUpdate(pos, dur);
                    }
                  }, 100);
                }

                function kotoPlay() { runOrQueue(function(p) { if (p.playVideo) p.playVideo(); }); }
                function kotoPause() { runOrQueue(function(p) { if (p.pauseVideo) p.pauseVideo(); }); }
                function kotoSeek(sec) { runOrQueue(function(p) { if (p.seekTo) p.seekTo(sec, true); }); }
                function kotoSetSpeed(rate) { runOrQueue(function(p) { if (p.setPlaybackRate) p.setPlaybackRate(rate); }); }
                function kotoSetMuted(muted) {
                  runOrQueue(function(p) {
                    if (muted && p.mute) p.mute();
                    else if (!muted && p.unMute) p.unMute();
                  });
                }
              </script>
              <script src="https://www.youtube.com/iframe_api" async></script>
            </body>
            </html>
        """.trimIndent()
    }
}
