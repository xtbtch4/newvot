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
        val clamped = volumeFraction.coerceIn(0f, 1f)
        val pct = (clamped * 100f).roundToInt()
        val muted = clamped <= 0.005f
        eval(
            """
            (function(){
              window.__ntTargetVol = $clamped;
              window.__ntTargetMuted = $muted;
              if (window.__ntApplyVolume) { window.__ntApplyVolume(); }
              try {
                if (window.ntPlayer) {
                  if ($muted && window.ntPlayer.mute) { window.ntPlayer.mute(); }
                  else if (window.ntPlayer.unMute) { window.ntPlayer.unMute(); }
                  if (window.ntPlayer.setVolume) { window.ntPlayer.setVolume($pct); }
                }
              } catch(e) {}
            })();
            """.trimIndent()
        )
    }

    fun setPlaybackRate(rate: Float) {
        val clamped = rate.coerceIn(0.5f, 2.0f)
        eval(
            """
            (function(){
              window.__ntTargetRate = $clamped;
              if (window.__ntApplyRate) { window.__ntApplyRate(); }
              try {
                if (window.ntPlayer && window.ntPlayer.setPlaybackRate) {
                  window.ntPlayer.setPlaybackRate($clamped);
                }
              } catch(e) {}
            })();
            """.trimIndent()
        )
    }

    fun pause() {
        eval(
            """
            (function(){
              try { if (window.ntPlayer && window.ntPlayer.pauseVideo) window.ntPlayer.pauseVideo(); } catch(e) {}
              try { var v = document.querySelector('video'); if (v) v.pause(); } catch(e) {}
            })();
            """.trimIndent()
        )
    }

    fun play() {
        eval(
            """
            (function(){
              try { if (window.ntPlayer && window.ntPlayer.playVideo) window.ntPlayer.playVideo(); } catch(e) {}
              try { var v = document.querySelector('video'); if (v) v.play(); } catch(e) {}
            })();
            """.trimIndent()
        )
    }

    fun seekTo(seconds: Double) {
        eval(
            """
            (function(){
              try { if (window.ntPlayer && window.ntPlayer.seekTo) window.ntPlayer.seekTo($seconds, true); } catch(e) {}
              try { var v = document.querySelector('video'); if (v) v.currentTime = $seconds; } catch(e) {}
            })();
            """.trimIndent()
        )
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
    val latestVolume by rememberUpdatedState(volumeFraction)
    val latestSpeed by rememberUpdatedState(playbackSpeed)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val safeVideoId = remember(videoId) {
        videoId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(11)
    }
    val html = remember(safeVideoId) { buildYouTubeHtml(safeVideoId) }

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
                    userAgentString =
                        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
                }
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        // Allow embedded iframe/sub-resource navigations only; block leaving the player shell
                        if (request?.isForMainFrame == true) {
                            return true
                        }
                        val host = request?.url?.host.orEmpty()
                        return !(host.contains("youtube.com") ||
                            host.contains("youtube-nocookie.com") ||
                            host.contains("googlevideo.com") ||
                            host.contains("ytimg.com"))
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        // Inject universal HTML5 <video> hook as defense-in-depth (works on embed AND m.youtube.com)
                        view?.evaluateJavascript(
                            buildVideoHookJs(latestVolume, latestSpeed),
                            null
                        )
                    }
                }
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onReady(duration: Double) {
                            mainHandler.post {
                                controller.setVolume(latestVolume)
                                controller.setPlaybackRate(latestSpeed)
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
                loadDataWithBaseURL(
                    "https://www.youtube.com",
                    html,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        },
        update = { view ->
            controller.webView = view
        }
    )
}

/**
 * Universal JavaScript hook that binds directly to any HTML5 <video> element on the page
 * (or inside YouTube's player DOM). Enforces volume/mute and sends real-time play/pause/seek
 * state directly to Kotlin's NTBridge even if the YouTube IFrame JS API is blocked or delayed.
 */
private fun buildVideoHookJs(initialVolume: Float, initialSpeed: Float): String {
    val vol = initialVolume.coerceIn(0f, 1f)
    val muted = vol <= 0.005f
    val rate = initialSpeed.coerceIn(0.5f, 2.0f)
    return """
(function() {
  window.__ntTargetVol = $vol;
  window.__ntTargetMuted = $muted;
  window.__ntTargetRate = $rate;

  if (window.__ntHookInstalled) {
    if (window.__ntApplyVolume) window.__ntApplyVolume();
    if (window.__ntApplyRate) window.__ntApplyRate();
    return;
  }
  window.__ntHookInstalled = true;

  var boundVideos = new WeakSet();

  function hideChrome() {
    if (location.hostname.indexOf('m.youtube.com') === -1) return;
    if (document.getElementById('nt-hide-chrome')) return;
    var st = document.createElement('style');
    st.id = 'nt-hide-chrome';
    st.textContent = 'ytm-mobile-topbar-renderer, #header-bar, ytm-single-column-watch-next-results-renderer, .watch-below-the-player { display: none !important; } body, #player-container-id { background: #000 !important; margin: 0 !important; padding: 0 !important; }';
    document.head && document.head.appendChild(st);
  }

  function sendState(video, forcePlaying) {
    if (!video || !window.NTBridge) return;
    try {
      var cur = isFinite(video.currentTime) ? video.currentTime : 0;
      var dur = isFinite(video.duration) && video.duration > 0 ? video.duration : 0;
      var playing = (typeof forcePlaying === 'boolean')
        ? forcePlaying
        : (!video.paused && !video.ended && video.readyState >= 2);
      window.NTBridge.onTimeUpdate(cur, dur, playing);
    } catch (e) {}
  }

  window.__ntApplyVolume = function() {
    var videos = document.querySelectorAll('video');
    for (var i = 0; i < videos.length; i++) {
      var v = videos[i];
      try {
        var target = (typeof window.__ntTargetVol === 'number') ? window.__ntTargetVol : 1;
        var shouldMute = !!window.__ntTargetMuted || target <= 0.005;
        if (Math.abs(v.volume - target) > 0.01) {
          v.volume = target;
        }
        if (v.muted !== shouldMute) {
          v.muted = shouldMute;
        }
      } catch (e) {}
    }
  };

  window.__ntApplyRate = function() {
    var videos = document.querySelectorAll('video');
    for (var i = 0; i < videos.length; i++) {
      var v = videos[i];
      try {
        var target = (typeof window.__ntTargetRate === 'number') ? window.__ntTargetRate : 1;
        if (Math.abs(v.playbackRate - target) > 0.01) {
          v.playbackRate = target;
        }
      } catch (e) {}
    }
  };

  function bindVideo(v) {
    if (!v || boundVideos.has(v)) return;
    boundVideos.add(v);
    window.__ntApplyVolume();
    window.__ntApplyRate();

    v.addEventListener('loadedmetadata', function() {
      if (window.NTBridge && isFinite(v.duration) && v.duration > 0) {
        window.NTBridge.onReady(v.duration);
      }
      window.__ntApplyVolume();
      sendState(v);
    });
    v.addEventListener('play', function() { window.__ntApplyVolume(); sendState(v, true); });
    v.addEventListener('playing', function() { window.__ntApplyVolume(); sendState(v, true); });
    v.addEventListener('pause', function() { sendState(v, false); });
    v.addEventListener('ended', function() { sendState(v, false); });
    v.addEventListener('waiting', function() { sendState(v, false); });
    v.addEventListener('stalled', function() { sendState(v, false); });
    v.addEventListener('seeking', function() { sendState(v); });
    v.addEventListener('seeked', function() { sendState(v); });
    v.addEventListener('volumechange', function() {
      var target = (typeof window.__ntTargetVol === 'number') ? window.__ntTargetVol : 1;
      var shouldMute = !!window.__ntTargetMuted || target <= 0.005;
      if (Math.abs(v.volume - target) > 0.02 || v.muted !== shouldMute) {
        window.__ntApplyVolume();
      }
    });
  }

  function scanAndSync() {
    hideChrome();
    var videos = document.querySelectorAll('video');
    if (videos.length > 0) {
      var main = videos[0];
      bindVideo(main);
      window.__ntApplyVolume();
      sendState(main);
    }
  }

  var observer = new MutationObserver(scanAndSync);
  if (document.documentElement) {
    observer.observe(document.documentElement, { childList: true, subtree: true });
  }
  setInterval(scanAndSync, 250);
  scanAndSync();
})();
""".trimIndent()
}

private fun buildYouTubeHtml(safeId: String): String = """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
<style>
  * { margin: 0; padding: 0; box-sizing: border-box; }
  html, body { width: 100%; height: 100%; background: #000; overflow: hidden; }
  #player { width: 100%; height: 100%; border: 0; }
</style>
</head>
<body>
<div id="player"></div>
<script src="https://www.youtube.com/iframe_api"></script>
<script>
  var ntPlayer = null;
  var ntTimer = null;
  var isPlaying = false;
  window.__ntTargetVol = 1;
  window.__ntTargetMuted = false;
  window.__ntTargetRate = 1;

  function applyApiVolume() {
    if (!ntPlayer) return;
    try {
      var vol = (typeof window.__ntTargetVol === 'number') ? window.__ntTargetVol : 1;
      var muted = !!window.__ntTargetMuted || vol <= 0.005;
      if (muted && ntPlayer.mute) ntPlayer.mute();
      else if (ntPlayer.unMute) ntPlayer.unMute();
      if (ntPlayer.setVolume) ntPlayer.setVolume(Math.round(vol * 100));
    } catch (e) {}
  }

  window.__ntApplyVolume = applyApiVolume;
  window.__ntApplyRate = function() {
    if (!ntPlayer || !ntPlayer.setPlaybackRate) return;
    try { ntPlayer.setPlaybackRate(window.__ntTargetRate || 1); } catch (e) {}
  };

  function emitState(playingOverride) {
    if (!ntPlayer || !ntPlayer.getCurrentTime || !window.NTBridge) return;
    try {
      var cur = ntPlayer.getCurrentTime() || 0;
      var d = ntPlayer.getDuration() || 0;
      var st = (ntPlayer.getPlayerState) ? ntPlayer.getPlayerState() : -1;
      var playing = (typeof playingOverride === 'boolean')
        ? playingOverride
        : (st === 1);
      isPlaying = playing;
      window.NTBridge.onTimeUpdate(cur, d, playing);
    } catch (err) {}
  }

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
        enablejsapi: 1,
        origin: 'https://www.youtube.com'
      },
      events: {
        onReady: function() {
          var dur = 0;
          try { dur = ntPlayer.getDuration() || 0; } catch (err) {}
          applyApiVolume();
          if (window.NTBridge) window.NTBridge.onReady(dur);
          if (ntTimer) clearInterval(ntTimer);
          ntTimer = setInterval(function() {
            applyApiVolume();
            emitState();
          }, 220);
        },
        onStateChange: function(e) {
          var playing = (e.data === 1);
          applyApiVolume();
          emitState(playing);
        },
        onError: function(e) {
          if (window.NTBridge) window.NTBridge.onError(e.data || -1);
        }
      }
    });
  }
</script>
</body>
</html>
""".trimIndent()
