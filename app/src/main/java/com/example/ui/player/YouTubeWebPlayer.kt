package com.example.ui.player

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt

class YouTubePlayerController {
    internal var webView: WebView? = null

    fun setVolume(volumeFraction: Float) {
        val pct = (volumeFraction.coerceIn(0f, 1f) * 100f).roundToInt()
        eval("if(window.ntPlayer && ntPlayer.setVolume){ntPlayer.setVolume($pct);}")
    }

    fun setPlaybackRate(rate: Float) {
        val clamped = rate.coerceIn(0.5f, 2.0f)
        eval("if(window.ntPlayer && ntPlayer.setPlaybackRate){ntPlayer.setPlaybackRate($clamped);}")
    }

    fun pause() {
        eval("if(window.ntPlayer && ntPlayer.pauseVideo){ntPlayer.pauseVideo();}")
    }

    fun play() {
        eval("if(window.ntPlayer && ntPlayer.playVideo){ntPlayer.playVideo();}")
    }

    fun seekTo(seconds: Double) {
        eval("if(window.ntPlayer && ntPlayer.seekTo){ntPlayer.seekTo($seconds, true);}")
    }

    private fun eval(js: String) {
        webView?.post { webView?.evaluateJavascript(js, null) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeWebPlayer(
    videoId: String,
    controller: YouTubePlayerController,
    volumeFraction: Float,
    playbackSpeed: Float,
    onTimeUpdate: (currentSeconds: Double, durationSeconds: Double, isPlaying: Boolean) -> Unit,
    onPlayerReady: (durationSeconds: Double) -> Unit,
    onEmbedError: (errorCode: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestTimeUpdate by rememberUpdatedState(onTimeUpdate)
    val latestReady by rememberUpdatedState(onPlayerReady)
    val latestError by rememberUpdatedState(onEmbedError)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val html = remember(videoId) { buildYouTubeHtml(videoId) }

    LaunchedEffect(volumeFraction) {
        controller.setVolume(volumeFraction)
    }

    LaunchedEffect(playbackSpeed) {
        controller.setPlaybackRate(playbackSpeed)
    }

    DisposableEffect(Unit) {
        onDispose {
            controller.webView = null
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("NTBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(0xFF000000.toInt())
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    cacheMode = WebSettings.LOAD_DEFAULT
                    userAgentString = settings.userAgentString + " NewTubeVOT/1.0"
                }
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val host = request?.url?.host.orEmpty()
                        return !(host.contains("youtube.com") ||
                            host.contains("youtube-nocookie.com") ||
                            host.contains("googlevideo.com") ||
                            host.contains("ytimg.com"))
                    }
                }
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onReady(duration: Double) {
                            mainHandler.post {
                                controller.setVolume(volumeFraction)
                                controller.setPlaybackRate(playbackSpeed)
                                latestReady(duration)
                            }
                        }

                        @JavascriptInterface
                        fun onTimeUpdate(current: Double, duration: Double, playing: Boolean) {
                            mainHandler.post {
                                latestTimeUpdate(current, duration, playing)
                            }
                        }

                        @JavascriptInterface
                        fun onError(code: Int) {
                            mainHandler.post {
                                latestError(code)
                            }
                        }
                    },
                    "NTBridge"
                )
                controller.webView = this
                webViewRef = this
                loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "UTF-8", null)
            }
        },
        update = { view ->
            controller.webView = view
        }
    )
}

private fun buildYouTubeHtml(videoId: String): String {
    val safeId = videoId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(11)
    return """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<style>
  * { margin: 0; padding: 0; box-sizing: border-box; }
  html, body { width: 100%; height: 100%; background: #000; overflow: hidden; }
  #player { width: 100%; height: 100%; }
</style>
</head>
<body>
<div id="player"></div>
<script src="https://www.youtube.com/iframe_api"></script>
<script>
  var ntPlayer = null;
  var ntTimer = null;
  var isPlaying = false;

  function onYouTubeIframeAPIReady() {
    ntPlayer = new YT.Player('player', {
      width: '100%',
      height: '100%',
      videoId: '$safeId',
      playerVars: {
        autoplay: 1,
        playsinline: 1,
        controls: 1,
        rel: 0,
        modestbranding: 1,
        fs: 1,
        iv_load_policy: 3,
        origin: 'https://www.youtube.com'
      },
      events: {
        onReady: function(e) {
          var dur = 0;
          try { dur = ntPlayer.getDuration() || 0; } catch(err) {}
          NTBridge.onReady(dur);
          if (ntTimer) clearInterval(ntTimer);
          ntTimer = setInterval(function() {
            if (!ntPlayer || !ntPlayer.getCurrentTime) return;
            try {
              var cur = ntPlayer.getCurrentTime() || 0;
              var d = ntPlayer.getDuration() || 0;
              NTBridge.onTimeUpdate(cur, d, isPlaying);
            } catch(err) {}
          }, 250);
        },
        onStateChange: function(e) {
          isPlaying = (e.data === YT.PlayerState.PLAYING);
          try {
            var cur = ntPlayer.getCurrentTime() || 0;
            var d = ntPlayer.getDuration() || 0;
            NTBridge.onTimeUpdate(cur, d, isPlaying);
          } catch(err) {}
        },
        onError: function(e) {
          NTBridge.onError(e.data || -1);
        }
      }
    });
  }
</script>
</body>
</html>
""".trimIndent()
}
