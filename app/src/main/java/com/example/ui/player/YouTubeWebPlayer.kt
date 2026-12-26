package com.example.ui.player

import android.annotation.SuppressLint
import android.graphics.Bitmap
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

class YouTubePlayerController {
    internal var webView: WebView? = null

    fun setVolume(volumeFraction: Float) {
        val clamped = volumeFraction.coerceIn(0f, 1f)
        val muted = clamped <= 0.005f
        eval(
            """
            (function(){
              window.__ntTargetVol = $clamped;
              window.__ntTargetMuted = $muted;
              if (window.__ntApplyVolume) { window.__ntApplyVolume(); }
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
            })();
            """.trimIndent()
        )
    }

    fun pause() {
        eval("try { var v = document.querySelector('video'); if (v) v.pause(); } catch(e) {}")
    }

    fun play() {
        eval("try { var v = document.querySelector('video'); if (v) v.play(); } catch(e) {}")
    }

    fun seekTo(seconds: Double) {
        eval("try { var v = document.querySelector('video'); if (v) v.currentTime = $seconds; } catch(e) {}")
    }

    private fun eval(js: String) {
        webView?.post { webView?.evaluateJavascript(js, null) }
    }
}

/**
 * Plays YouTube videos directly via m.youtube.com inside WebView to avoid iframe Error 152-4
 * and embed restrictions (101/150). Injects a same-origin HTML5 <video> controller hook that:
 *  - Hides mobile YouTube chrome so only the video player fills the 16:9 viewport
 *  - Controls volume/mute and playbackRate directly on the <video> element
 *  - Immediately forwards play/pause/waiting/ended/seeking/time updates to NTBridge
 */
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
    val watchUrl = remember(safeVideoId) {
        "https://m.youtube.com/watch?v=$safeVideoId&autoplay=1"
    }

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
                        val url = request?.url ?: return true
                        val scheme = url.scheme.orEmpty()
                        if (scheme != "https" && scheme != "http") {
                            // Block intent:// or vnd.youtube:// redirects to external YouTube app
                            return true
                        }
                        val host = url.host.orEmpty()
                        return !(host.contains("youtube.com") ||
                            host.contains("youtu.be") ||
                            host.contains("googlevideo.com") ||
                            host.contains("ytimg.com") ||
                            host.contains("google.com") ||
                            host.contains("gstatic.com"))
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        view?.evaluateJavascript(
                            buildVideoHookJs(latestVolume, latestSpeed),
                            null
                        )
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        view?.evaluateJavascript(
                            buildVideoHookJs(latestVolume, latestSpeed),
                            null
                        )
                    }

                    override fun doUpdateVisitedHistory(
                        view: WebView?,
                        url: String?,
                        isReload: Boolean
                    ) {
                        super.doUpdateVisitedHistory(view, url, isReload)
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
                loadUrl(watchUrl)
            }
        },
        update = { view ->
            controller.webView = view
        }
    )
}

/**
 * Same-origin HTML5 <video> hook for m.youtube.com.
 * Hides top navigation bar / below-player feed and binds directly to the active <video> element
 * for rock-solid volume/mute, playbackRate, and real-time play/pause/seek synchronization.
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
    if (window.__ntHideChrome) window.__ntHideChrome();
    return;
  }
  window.__ntHookInstalled = true;

  var boundVideos = new WeakSet();
  var lastReportedPlaying = null;
  var lastReportedTime = -1;

  function hideChrome() {
    var st = document.getElementById('nt-hide-chrome');
    if (!st && document.head) {
      st = document.createElement('style');
      st.id = 'nt-hide-chrome';
      st.textContent = [
        'ytm-mobile-topbar-renderer, #header-bar, .mobile-topbar-header, ytm-header-bar,',
        'ytm-app-banner, ytm-upsell-dialog-renderer, tp-yt-paper-dialog,',
        'ytm-single-column-watch-next-results-renderer, ytm-item-section-renderer,',
        '.watch-below-the-player, ytm-watch-metadata, .player-size-action-bar { display: none !important; }',
        'html, body, ytm-app, ytm-watch { background: #000 !important; margin: 0 !important; padding: 0 !important; overflow: hidden !important; height: 100% !important; width: 100% !important; }',
        '#player-container-id, #player, .player-container, .html5-video-player, #movie_player {',
        '  position: fixed !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important; max-height: 100vh !important; z-index: 99999 !important; background: #000 !important;',
        '}',
        '.html5-video-container, video {',
        '  width: 100vw !important; height: 100vh !important; left: 0 !important; top: 0 !important; object-fit: contain !important;',
        '}'
      ].join('\n');
      document.head.appendChild(st);
    }
    try { window.scrollTo(0, 0); } catch (e) {}
  }
  window.__ntHideChrome = hideChrome;

  function pickMainVideo() {
    var videos = document.querySelectorAll('video');
    if (!videos || videos.length === 0) return null;
    for (var i = 0; i < videos.length; i++) {
      if (videos[i].src || videos[i].currentSrc || videos[i].duration > 0) {
        return videos[i];
      }
    }
    return videos[0];
  }

  function applyVolumeToVideo(v) {
    if (!v) return;
    try {
      var target = (typeof window.__ntTargetVol === 'number') ? window.__ntTargetVol : 1;
      var shouldMute = !!window.__ntTargetMuted || target <= 0.005;
      var desiredVol = shouldMute ? 0 : Math.max(0, Math.min(1, target));
      if (v.muted !== shouldMute) {
        v.muted = shouldMute;
      }
      if (Math.abs(v.volume - desiredVol) > 0.01) {
        v.volume = desiredVol;
      }
    } catch (e) {}
  }

  window.__ntApplyVolume = function() {
    var videos = document.querySelectorAll('video');
    for (var i = 0; i < videos.length; i++) {
      applyVolumeToVideo(videos[i]);
    }
  };

  window.__ntApplyRate = function() {
    var videos = document.querySelectorAll('video');
    for (var i = 0; i < videos.length; i++) {
      try {
        var target = (typeof window.__ntTargetRate === 'number') ? window.__ntTargetRate : 1;
        if (Math.abs(videos[i].playbackRate - target) > 0.01) {
          videos[i].playbackRate = target;
        }
      } catch (e) {}
    }
  };

  function sendState(v, forcePlaying) {
    if (!v || !window.NTBridge) return;
    try {
      var cur = isFinite(v.currentTime) ? v.currentTime : 0;
      var dur = (isFinite(v.duration) && v.duration > 0) ? v.duration : 0;
      var playing = (typeof forcePlaying === 'boolean')
        ? forcePlaying
        : (!v.paused && !v.ended && v.readyState >= 2);
      if (playing === lastReportedPlaying && Math.abs(cur - lastReportedTime) < 0.08 && typeof forcePlaying !== 'boolean') {
        return;
      }
      lastReportedPlaying = playing;
      lastReportedTime = cur;
      window.NTBridge.onTimeUpdate(cur, dur, playing);
    } catch (e) {}
  }

  function bindVideo(v) {
    if (!v || boundVideos.has(v)) return;
    boundVideos.add(v);
    applyVolumeToVideo(v);
    window.__ntApplyRate();

    v.addEventListener('loadedmetadata', function() {
      if (window.NTBridge && isFinite(v.duration) && v.duration > 0) {
        window.NTBridge.onReady(v.duration);
      }
      applyVolumeToVideo(v);
      sendState(v);
    });
    v.addEventListener('play', function() { applyVolumeToVideo(v); sendState(v, true); });
    v.addEventListener('playing', function() { applyVolumeToVideo(v); sendState(v, true); });
    v.addEventListener('pause', function() { sendState(v, false); });
    v.addEventListener('ended', function() { sendState(v, false); });
    v.addEventListener('waiting', function() { sendState(v, false); });
    v.addEventListener('stalled', function() { sendState(v, false); });
    v.addEventListener('emptied', function() { sendState(v, false); });
    v.addEventListener('seeking', function() { sendState(v, false); });
    v.addEventListener('seeked', function() { sendState(v); });
    v.addEventListener('volumechange', function() {
      var target = (typeof window.__ntTargetVol === 'number') ? window.__ntTargetVol : 1;
      var shouldMute = !!window.__ntTargetMuted || target <= 0.005;
      if (Math.abs(v.volume - (shouldMute ? 0 : target)) > 0.02 || v.muted !== shouldMute) {
        applyVolumeToVideo(v);
      }
    });
  }

  function scanAndSync() {
    hideChrome();
    var main = pickMainVideo();
    if (main) {
      bindVideo(main);
      applyVolumeToVideo(main);
      sendState(main);
    }
  }

  var observer = new MutationObserver(scanAndSync);
  if (document.documentElement) {
    observer.observe(document.documentElement, { childList: true, subtree: true });
  }
  setInterval(scanAndSync, 200);
  scanAndSync();
})();
""".trimIndent()
}
