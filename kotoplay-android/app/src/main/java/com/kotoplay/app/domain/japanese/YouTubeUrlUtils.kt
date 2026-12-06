package com.kotoplay.app.domain.japanese

object YouTubeUrlUtils {

    private val PATTERNS = listOf(
        Regex("""(?:youtube\.com/watch\?(?:.*&)?v=)([A-Za-z0-9_-]{11})"""),
        Regex("""(?:youtu\.be/)([A-Za-z0-9_-]{11})"""),
        Regex("""(?:youtube\.com/shorts/)([A-Za-z0-9_-]{11})"""),
        Regex("""(?:youtube\.com/embed/)([A-Za-z0-9_-]{11})"""),
        Regex("""(?:youtube\.com/live/)([A-Za-z0-9_-]{11})""")
    )

    fun extractVideoId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.matches(Regex("""^[A-Za-z0-9_-]{11}$"""))) return trimmed
        for (regex in PATTERNS) {
            val match = regex.find(trimmed)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    fun isYouTubeUrl(url: String): Boolean = extractVideoId(url) != null

    /**
     * Gera o HTML embarcado do YouTube IFrame Player API com ponte JS -> Android (`KotoYT`)
     * para sincronizar as legendas nativas clicáveis do KotoPlay em tempo real.
     */
    fun buildEmbedHtml(videoId: String, startSeconds: Int = 0): String = """
        <!DOCTYPE html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
          <style>
            html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: #000; overflow: hidden; }
            #player { position: fixed; inset: 0; width: 100%; height: 100%; }
          </style>
        </head>
        <body>
          <div id="player"></div>
          <script src="https://www.youtube.com/iframe_api"></script>
          <script>
            var ytPlayer = null;
            var ticker = null;
            function onYouTubeIframeAPIReady() {
              ytPlayer = new YT.Player('player', {
                videoId: '$videoId',
                playerVars: {
                  playsinline: 1,
                  controls: 0,
                  rel: 0,
                  modestbranding: 1,
                  cc_load_policy: 0,
                  fs: 0,
                  start: $startSeconds
                },
                events: {
                  onReady: function(e) {
                    if (window.KotoYT) {
                      window.KotoYT.onReady(Math.floor((ytPlayer.getDuration() || 0) * 1000));
                    }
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
                  }
                }
              });
            }
            function startTicker() {
              if (ticker) clearInterval(ticker);
              ticker = setInterval(function() {
                if (ytPlayer && ytPlayer.getCurrentTime && window.KotoYT) {
                  var pos = Math.floor(ytPlayer.getCurrentTime() * 1000);
                  var dur = Math.floor((ytPlayer.getDuration() || 0) * 1000);
                  window.KotoYT.onTimeUpdate(pos, dur);
                }
              }, 100);
            }
            function kotoPlay() { if (ytPlayer && ytPlayer.playVideo) ytPlayer.playVideo(); }
            function kotoPause() { if (ytPlayer && ytPlayer.pauseVideo) ytPlayer.pauseVideo(); }
            function kotoSeek(sec) { if (ytPlayer && ytPlayer.seekTo) ytPlayer.seekTo(sec, true); }
            function kotoSetSpeed(rate) { if (ytPlayer && ytPlayer.setPlaybackRate) ytPlayer.setPlaybackRate(rate); }
          </script>
        </body>
        </html>
    """.trimIndent()
}
