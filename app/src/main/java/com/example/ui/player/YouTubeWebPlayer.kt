package com.example.ui.player

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import java.io.ByteArrayInputStream
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONArray

class YouTubePlayerController {
    internal var webView: WebView? = null
    internal var exitFullscreenAction: (() -> Unit)? = null

    fun setVolume(volumeFraction: Float) {
        val clamped = volumeFraction.coerceIn(0f, 1f)
        val muted = clamped <= 0.005f
        eval(
            """
            (function(){
              window.__ntTargetVol = $clamped;
              window.__ntTargetMuted = $muted;
              if (window.__ntApplyVolume) { window.__ntApplyVolume(true); }
            })();
            """.trimIndent()
        )
    }

    fun setPlaybackRate(rate: Float) {
        val clamped = rate.coerceIn(0.25f, 2.0f)
        eval(
            """
            (function(){
              window.__ntTargetRate = $clamped;
              if (window.__ntApplyRate) { window.__ntApplyRate(); }
            })();
            """.trimIndent()
        )
    }

    fun setQuality(qualityCode: String) {
        val safe = qualityCode.filter { it.isLetterOrDigit() || it == '_' }
        eval(
            """
            (function(){
              if (window.__ntSetQuality) { window.__ntSetQuality('$safe'); }
            })();
            """.trimIndent()
        )
    }

    fun setSubtitlesEnabled(enabled: Boolean) {
        eval(
            """
            (function(){
              window.__ntSubtitlesEnabled = $enabled;
              if (window.__ntApplySubtitles) { window.__ntApplySubtitles(); }
            })();
            """.trimIndent()
        )
    }

    fun pause() {
        eval(
            """
            try {
              window.__ntUserPaused = true;
              var mp = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
              if (mp && typeof mp.pauseVideo === 'function') { try { mp.pauseVideo(); } catch(e) {} }
              var v = window.__ntPickMainVideo ? window.__ntPickMainVideo() : document.querySelector('video');
              if (v && !v.paused) { v.pause(); }
            } catch(e) {}
            """.trimIndent()
        )
    }

    fun play() {
        eval(
            """
            try {
              window.__ntUserPaused = false;
              window.__ntStallSince = 0;
              if (window.__ntResumeAudioCtx) window.__ntResumeAudioCtx();
              var mp = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
              if (mp && typeof mp.playVideo === 'function') { try { mp.playVideo(); } catch(e) {} }
              var v = window.__ntPickMainVideo ? window.__ntPickMainVideo() : document.querySelector('video');
              if (v && v.paused) { var p = v.play(); if (p && p.catch) p.catch(function(){}); }
            } catch(e) {}
            """.trimIndent()
        )
    }

    fun seekTo(seconds: Double) {
        val target = seconds.coerceAtLeast(0.0)
        eval(
            """
            (function(){
              try {
                window.__ntLastSeekTarget = $target;
                window.__ntLastSeekAt = Date.now();
                window.__ntStallSince = 0;
                var mp = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                var v = window.__ntPickMainVideo ? window.__ntPickMainVideo() : document.querySelector('video');
                if (mp && typeof mp.seekTo === 'function') {
                  mp.seekTo($target, true);
                  if (!window.__ntUserPaused && typeof mp.playVideo === 'function') {
                    try { mp.playVideo(); } catch(e) {}
                  }
                } else if (v) {
                  v.currentTime = $target;
                  if (!window.__ntUserPaused && v.paused) {
                    var p = v.play(); if (p && p.catch) p.catch(function(){});
                  }
                }
                // One-shot watchdog if decoder stalls spinning right after seek
                var seekStamp = window.__ntLastSeekAt;
                setTimeout(function() {
                  if (window.__ntLastSeekAt !== seekStamp || window.__ntUserPaused || window.__ntAdPlaying) return;
                  var vv = window.__ntPickMainVideo ? window.__ntPickMainVideo() : document.querySelector('video');
                  var mpp = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                  if (!vv || vv.ended) return;
                  if (vv.readyState < 3 || vv.seeking) {
                    if (mpp && typeof mpp.seekTo === 'function') {
                      try { mpp.seekTo($target, true); } catch(e) {}
                      try { if (typeof mpp.playVideo === 'function') mpp.playVideo(); } catch(e) {}
                    } else {
                      try { vv.currentTime = $target; } catch(e) {}
                    }
                  }
                }, 1800);
              } catch(e) {}
            })();
            """.trimIndent()
        )
    }

    /**
     * Robust recovery after exiting fullscreen on Android Chromium WebView:
     *  - Exits document.fullscreenElement if still active so YouTube doesn't stay stuck
     *  - Resumes WebView timers & AudioContext (suspended AudioContext freezes <video> clocks!)
     *  - Tries both movie_player.playVideo() and video.play() at staggered intervals
     *  - If playback is still frozen/dead after ~1.3s (and user didn't pause), triggers a clean
     *    one-shot reload at the exact last good timestamp via NTBridge.onRequestReload().
     */
    fun recoverAfterFullscreenExit() {
        val wv = webView ?: return
        wv.post {
            wv.onResume()
            wv.resumeTimers()
        }
        val attemptJs = """
            (function(){
              try {
                if (document.fullscreenElement && document.exitFullscreen) {
                  document.exitFullscreen().catch(function(){});
                } else if (document.webkitFullscreenElement && document.webkitExitFullscreen) {
                  document.webkitExitFullscreen();
                }
                if (window.__ntHideChrome) window.__ntHideChrome();
                if (window.__ntResumeAudioCtx) window.__ntResumeAudioCtx();
                if (window.__ntApplyVolume) window.__ntApplyVolume(true);
                if (window.__ntApplyRate) window.__ntApplyRate();
                if (!window.__ntUserPaused) {
                  var mp = document.getElementById('movie_player');
                  if (mp && typeof mp.playVideo === 'function') {
                    try { mp.playVideo(); } catch(e) {}
                  }
                  var v = window.__ntPickMainVideo ? window.__ntPickMainVideo() : document.querySelector('video');
                  if (v && !v.ended) {
                    var p = v.play();
                    if (p && p.catch) p.catch(function(){});
                  }
                }
              } catch(e) {}
            })();
        """.trimIndent()

        val watchCheckJs = """
            (function(){
              try {
                if (window.__ntUserPaused) return;
                var v = window.__ntPickMainVideo ? window.__ntPickMainVideo() : document.querySelector('video');
                var t = (window.__ntLastGoodTime && isFinite(window.__ntLastGoodTime)) ? window.__ntLastGoodTime : 0;
                if (!v || v.readyState === 0 || v.error) {
                  if (window.NTBridge && window.NTBridge.onRequestReload) {
                    window.NTBridge.onRequestReload(t);
                  }
                  return;
                }
                if (v.paused && !v.ended) {
                  if (window.__ntResumeAudioCtx) window.__ntResumeAudioCtx();
                  var mp = document.getElementById('movie_player');
                  if (mp && typeof mp.playVideo === 'function') {
                    try { mp.playVideo(); } catch(e) {}
                  }
                  var p = v.play();
                  if (p && p.then) {
                    p.catch(function() {
                      if (window.NTBridge && window.NTBridge.onRequestReload) {
                        window.NTBridge.onRequestReload(isFinite(v.currentTime) && v.currentTime > 0 ? v.currentTime : t);
                      }
                    });
                  }
                }
                // Check if time actually advances over next 700ms
                var beforeT = isFinite(v.currentTime) ? v.currentTime : 0;
                setTimeout(function() {
                  if (window.__ntUserPaused) return;
                  var vv = window.__ntPickMainVideo ? window.__ntPickMainVideo() : document.querySelector('video');
                  if (!vv || vv.ended) return;
                  var afterT = isFinite(vv.currentTime) ? vv.currentTime : 0;
                  if (vv.paused || Math.abs(afterT - beforeT) < 0.05) {
                    var resumeAt = Math.max(afterT, window.__ntLastGoodTime || 0);
                    if (window.NTBridge && window.NTBridge.onRequestReload) {
                      window.NTBridge.onRequestReload(resumeAt);
                    }
                  }
                }, 700);
              } catch(e) {}
            })();
        """.trimIndent()

        wv.postDelayed({ eval(attemptJs) }, 120)
        wv.postDelayed({ eval(attemptJs) }, 400)
        wv.postDelayed({ eval(watchCheckJs) }, 900)
    }

    fun exitFullscreen() {
        exitFullscreenAction?.invoke()
    }

    private fun eval(js: String) {
        webView?.post { webView?.evaluateJavascript(js, null) }
    }
}

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

fun applyImmersiveMode(activity: Activity?, enterFullscreen: Boolean) {
    if (activity == null) return
    val window = activity.window ?: return
    val decorView = window.decorView
    val controller = WindowCompat.getInsetsController(window, decorView)
    if (enterFullscreen) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        controller.show(WindowInsetsCompat.Type.systemBars())
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
}

/**
 * Plays YouTube videos directly via www.youtube.com inside WebView to avoid iframe Error 152-4
 * and keep MSE blob: streams same-origin for Web Audio GainNode volume control.
 * Shares cookies with Android's CookieManager so signed-in YouTube accounts personalize playback.
 * Includes black default video poster, safe JSON ad blocking, safe ad skipping, renderer crash
 * and stream error recovery with timestamp resume, and true immersive fullscreen.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubeWebPlayer(
    videoId: String,
    controller: YouTubePlayerController,
    volumeFraction: Float,
    playbackSpeed: Float,
    isAppFullscreen: Boolean,
    onFullscreenChange: (isFullscreen: Boolean, isCustomView: Boolean) -> Unit,
    onQualitiesUpdated: (qualities: List<String>, activeQuality: String) -> Unit,
    onTimeUpdate: (currentSeconds: Double, durationSeconds: Double, isPlaying: Boolean, isBuffering: Boolean) -> Unit,
    onPlayerReady: (durationSeconds: Double) -> Unit,
    onEmbedError: (errorCode: Int) -> Unit,
    modifier: Modifier = Modifier,
    pendingSeekSeconds: Double? = null,
    onSeekConsumed: () -> Unit = {},
    pendingPlayToggle: Boolean? = null,
    onPlayToggleConsumed: () -> Unit = {},
    pendingQuality: String? = null,
    onQualityConsumed: () -> Unit = {},
    subtitlesEnabled: Boolean = false
) {
    val latestTimeUpdate by rememberUpdatedState(onTimeUpdate)
    val latestReady by rememberUpdatedState(onPlayerReady)
    val latestError by rememberUpdatedState(onEmbedError)
    val latestVolume by rememberUpdatedState(volumeFraction)
    val latestSpeed by rememberUpdatedState(playbackSpeed)
    val latestSubtitles by rememberUpdatedState(subtitlesEnabled)
    val latestFullscreenChange by rememberUpdatedState(onFullscreenChange)
    val latestQualities by rememberUpdatedState(onQualitiesUpdated)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val blackPosterBitmap = remember {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
            eraseColor(AndroidColor.BLACK)
        }
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var customView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var hostActivity by remember { mutableStateOf<Activity?>(null) }
    var lastReloadAtMs by remember { mutableLongStateOf(0L) }
    var reloadWindowStartMs by remember { mutableLongStateOf(0L) }
    var reloadCountInWindow by remember { mutableIntStateOf(0) }
    var lastGoodTimeSeconds by remember(videoId) { mutableStateOf(0.0) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var prevAppFullscreen by remember { mutableStateOf(false) }

    val safeVideoId = remember(videoId) {
        videoId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(11)
    }
    val initialResumeSec = remember(safeVideoId, webViewGeneration) {
        if (webViewGeneration > 0) lastGoodTimeSeconds.toInt().coerceAtLeast(0) else 0
    }
    val watchUrl = remember(safeVideoId, initialResumeSec) {
        buildWatchUrl(safeVideoId, initialResumeSec)
    }

    val requestSafeReload: (Double) -> Unit = remember(safeVideoId) {
        { resumeSeconds ->
            val now = System.currentTimeMillis()
            if (now - reloadWindowStartMs > 60_000L) {
                reloadWindowStartMs = now
                reloadCountInWindow = 0
            }
            if (now - lastReloadAtMs >= 5000L && reloadCountInWindow < 3) {
                lastReloadAtMs = now
                reloadCountInWindow++
                val wv = webViewRef
                val vid = (wv?.tag as? String).orEmpty().ifBlank { safeVideoId }
                if (wv != null && vid.isNotEmpty()) {
                    val sec = maxOf(resumeSeconds, lastGoodTimeSeconds).toInt().coerceAtLeast(0)
                    wv.loadUrl(buildWatchUrl(vid, sec))
                }
            }
        }
    }

    val exitCustomFullscreen: () -> Unit = remember {
        {
            val cv = customView
            val cb = customViewCallback
            val act = hostActivity
            if (cv != null) {
                (act?.window?.decorView as? FrameLayout)?.removeView(cv)
                customView = null
            }
            if (cb != null) {
                try {
                    cb.onCustomViewHidden()
                } catch (_: Throwable) {
                }
                customViewCallback = null
            }
            applyImmersiveMode(act, false)
            latestFullscreenChange(false, false)
            controller.recoverAfterFullscreenExit()
        }
    }

    LaunchedEffect(volumeFraction) {
        controller.setVolume(volumeFraction)
    }

    LaunchedEffect(playbackSpeed) {
        controller.setPlaybackRate(playbackSpeed)
    }

    LaunchedEffect(subtitlesEnabled) {
        controller.setSubtitlesEnabled(subtitlesEnabled)
    }

    LaunchedEffect(pendingSeekSeconds) {
        if (pendingSeekSeconds != null) {
            controller.seekTo(pendingSeekSeconds)
            onSeekConsumed()
        }
    }

    LaunchedEffect(pendingPlayToggle) {
        if (pendingPlayToggle != null) {
            if (pendingPlayToggle) controller.play() else controller.pause()
            onPlayToggleConsumed()
        }
    }

    LaunchedEffect(pendingQuality) {
        if (pendingQuality != null) {
            controller.setQuality(pendingQuality)
            onQualityConsumed()
        }
    }

    // Handle app-driven fullscreen button transitions cleanly
    LaunchedEffect(isAppFullscreen) {
        val act = hostActivity
        if (customView == null) {
            applyImmersiveMode(act, isAppFullscreen)
            if (prevAppFullscreen && !isAppFullscreen) {
                controller.recoverAfterFullscreenExit()
            }
        }
        prevAppFullscreen = isAppFullscreen
    }

    DisposableEffect(Unit) {
        controller.exitFullscreenAction = { exitCustomFullscreen() }
        onDispose {
            controller.exitFullscreenAction = null
            val cv = customView
            val cb = customViewCallback
            val act = hostActivity
            if (cv != null) {
                (act?.window?.decorView as? FrameLayout)?.removeView(cv)
                customView = null
            }
            if (cb != null) {
                try {
                    cb.onCustomViewHidden()
                } catch (_: Throwable) {
                }
                customViewCallback = null
            }
            applyImmersiveMode(act, false)
            controller.webView = null
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("NTBridge")
                destroy()
            }
            webViewRef = null
        }
    }

    key(webViewGeneration) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                val activity = context.findActivity()
                hostActivity = activity
                WebView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(AndroidColor.BLACK)
                    runCatching {
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)
                    }
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        loadWithOverviewMode = true
                        useWideViewPort = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        cacheMode = WebSettings.LOAD_DEFAULT
                        userAgentString =
                            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun getDefaultVideoPoster(): Bitmap = blackPosterBitmap

                        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                            if (view == null) return
                            if (customView != null) {
                                callback?.onCustomViewHidden()
                                return
                            }
                            customView = view
                            customViewCallback = callback
                            view.setBackgroundColor(AndroidColor.BLACK)
                            val decor = activity?.window?.decorView as? FrameLayout
                            decor?.addView(
                                view,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                            applyImmersiveMode(activity, true)
                            latestFullscreenChange(true, true)
                        }

                        override fun onHideCustomView() {
                            exitCustomFullscreen()
                        }
                    }
                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val url = request?.url ?: return null
                            val host = url.host.orEmpty().lowercase()
                            val path = url.path.orEmpty().lowercase()
                            val adResponse = buildAdBlockResponse(host, path)
                            if (adResponse != null) {
                                return adResponse
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val url = request?.url ?: return true
                            val scheme = url.scheme.orEmpty()
                            if (scheme != "https" && scheme != "http") return true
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
                            view?.evaluateJavascript(buildVideoHookJs(latestVolume, latestSpeed, latestSubtitles), null)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            view?.evaluateJavascript(buildVideoHookJs(latestVolume, latestSpeed, latestSubtitles), null)
                        }

                        override fun doUpdateVisitedHistory(
                            view: WebView?,
                            url: String?,
                            isReload: Boolean
                        ) {
                            super.doUpdateVisitedHistory(view, url, isReload)
                            view?.evaluateJavascript(buildVideoHookJs(latestVolume, latestSpeed, latestSubtitles), null)
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: android.webkit.WebResourceError?
                        ) {
                            super.onReceivedError(view, request, error)
                            if (request?.isForMainFrame == true) {
                                mainHandler.postDelayed({
                                    requestSafeReload(lastGoodTimeSeconds)
                                }, 2500L)
                            }
                        }

                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: android.webkit.RenderProcessGoneDetail?
                        ): Boolean {
                            mainHandler.post {
                                val old = webViewRef
                                controller.webView = null
                                webViewRef = null
                                runCatching {
                                    old?.stopLoading()
                                    old?.removeJavascriptInterface("NTBridge")
                                    old?.destroy()
                                }
                                webViewGeneration += 1
                            }
                            return true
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
                            fun onTimeUpdate(current: Double, duration: Double, playing: Boolean, buffering: Boolean) {
                                mainHandler.post {
                                    if (current > 0.5 && current.isFinite()) {
                                        lastGoodTimeSeconds = current
                                    }
                                    webViewRef?.keepScreenOn = playing
                                    latestTimeUpdate(current, duration, playing, buffering)
                                }
                            }

                            @JavascriptInterface
                            fun onQualities(levelsJson: String, currentQuality: String) {
                                mainHandler.post {
                                    try {
                                        val arr = JSONArray(levelsJson)
                                        val list = buildList {
                                            for (i in 0 until arr.length()) {
                                                val code = arr.optString(i)
                                                if (code.isNotBlank()) add(code)
                                            }
                                        }
                                        latestQualities(list, currentQuality)
                                    } catch (_: Throwable) {
                                    }
                                }
                            }

                            @JavascriptInterface
                            fun onRequestReload(resumeSeconds: Double) {
                                mainHandler.post {
                                    requestSafeReload(resumeSeconds)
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
                    tag = safeVideoId
                    loadUrl(watchUrl)
                }
            },
            update = { view ->
                controller.webView = view
                if (view.tag != safeVideoId && safeVideoId.isNotEmpty()) {
                    view.tag = safeVideoId
                    lastGoodTimeSeconds = 0.0
                    reloadCountInWindow = 0
                    view.loadUrl(buildWatchUrl(safeVideoId, 0))
                }
            }
        )
    }
}

private fun buildWatchUrl(videoId: String, resumeSeconds: Int): String =
    if (resumeSeconds > 1) {
        "https://www.youtube.com/watch?v=$videoId&t=${resumeSeconds}s&autoplay=1"
    } else {
        "https://www.youtube.com/watch?v=$videoId&autoplay=1"
    }

/**
 * Same-origin HTML5 <video> hook for m.youtube.com.
 * Uses Web Audio API GainNode for 0%..100% volume control on Android WebView,
 * keeps AudioContext resumed across fullscreen/orientation changes so video clock never stalls,
 * tracks __ntLastGoodTime for zero-loss recovery reload if Chromium freezes on fullscreen exit,
 * and exposes movie_player quality levels & switching.
 */
private fun buildVideoHookJs(
    initialVolume: Float,
    initialSpeed: Float,
    initialSubtitlesEnabled: Boolean
): String {
    val vol = initialVolume.coerceIn(0f, 1f)
    val muted = vol <= 0.005f
    val rate = initialSpeed.coerceIn(0.25f, 2.0f)
    return """
(function() {
  window.__ntTargetVol = $vol;
  window.__ntTargetMuted = $muted;
  window.__ntTargetRate = $rate;
  window.__ntSubtitlesEnabled = $initialSubtitlesEnabled;

  if (window.__ntHookInstalled) {
    if (window.__ntEnsureObserver) window.__ntEnsureObserver();
    if (window.__ntApplyVolume) window.__ntApplyVolume(true);
    if (window.__ntApplyRate) window.__ntApplyRate();
    if (window.__ntApplySubtitles) window.__ntApplySubtitles();
    if (window.__ntHideChrome) window.__ntHideChrome();
    return;
  }
  window.__ntHookInstalled = true;
  window.__ntUserPaused = false;
  window.__ntTargetQuality = null;
  window.__ntLastGoodTime = 0;
  window.__ntAdPlaying = false;
  window.__ntStallSince = 0;
  window.__ntLastStallTime = -1;
  window.__ntObserverAttached = false;

  var boundVideos = new WeakSet();
  var audioNodes = new WeakMap();
  var audioCtx = null;
  var lastReportedPlaying = null;
  var lastReportedBuffering = null;
  var lastReportedTime = -1;
  var lastQualitiesKey = '';
  var lastMpVol = -1;
  var lastMpMuted = null;
  var lastSkippedAdKey = '';

  function ensureAudioCtx() {
    if (!audioCtx) {
      var AC = window.AudioContext || window.webkitAudioContext;
      if (AC) {
        try {
          audioCtx = new AC();
          audioCtx.onstatechange = function() {
            if (audioCtx && audioCtx.state === 'suspended' && !window.__ntUserPaused) {
              var v = pickMainVideo();
              if (v && !v.paused && !v.ended) {
                try { audioCtx.resume().catch(function(){}); } catch (e) {}
              }
            }
          };
        } catch (e) { audioCtx = null; }
      }
    }
    return audioCtx;
  }

  function resumeAudioCtx() {
    var ctx = ensureAudioCtx();
    if (!ctx) return;
    if (ctx.state !== 'running') {
      try {
        ctx.resume().then(function() {
          var v = pickMainVideo();
          if (v) attachGainNode(v);
        }).catch(function(){});
      } catch (e) {}
    } else {
      var v = pickMainVideo();
      if (v) attachGainNode(v);
    }
  }
  window.__ntResumeAudioCtx = resumeAudioCtx;

  function attachGainNode(v) {
    if (!v || audioNodes.has(v) || v.readyState < 1) return;
    var ctx = ensureAudioCtx();
    if (!ctx || ctx.state !== 'running') return;
    try {
      var srcUrl = v.currentSrc || v.src || '';
      if (!srcUrl) return;
      var isSameOrigin = srcUrl.indexOf('blob:') === 0 ||
        srcUrl.indexOf('data:') === 0 ||
        srcUrl.indexOf(location.origin) === 0 ||
        !!v.crossOrigin;
      if (!isSameOrigin) {
        return;
      }
      var source = ctx.createMediaElementSource(v);
      var gain = ctx.createGain();
      var target = (typeof window.__ntTargetVol === 'number') ? window.__ntTargetVol : 1;
      var shouldMute = !!window.__ntTargetMuted || target <= 0.005;
      var desiredVol = shouldMute ? 0 : Math.max(0, Math.min(1, target));
      gain.gain.value = desiredVol;
      source.connect(gain);
      gain.connect(ctx.destination);
      audioNodes.set(v, { source: source, gain: gain });
    } catch (e) {}
  }

  function hideChrome() {
    var st = document.getElementById('nt-hide-chrome');
    if (!st && document.head) {
      st = document.createElement('style');
      st.id = 'nt-hide-chrome';
      st.textContent = [
        '#masthead-container, ytd-masthead, #secondary, #below, #comments, #meta, ytd-watch-metadata,',
        '#related, ytd-merch-shelf-renderer, #chat, ytd-mini-guide-renderer, tp-yt-app-drawer, #guide,',
        '.ytp-pause-overlay, .ytp-ce-element, .ytp-endscreen-content, .ytp-cards-teaser,',
        '.video-ads, .ytp-ad-module, .ytp-ad-overlay-container, .ytp-ad-text-overlay,',
        '.ytp-ad-player-overlay, .ytp-ad-action-interstitial, ytd-ad-slot-renderer,',
        'ytd-in-feed-ad-layout-renderer, ytd-display-ad-renderer, ytd-promoted-sparkles-web-renderer,',
        '#player-ads, #masthead-ad, ytm-promoted-sparkles-web-renderer,',
        'ytm-mobile-topbar-renderer, #header-bar, .mobile-topbar-header, ytm-header-bar,',
        'ytm-app-banner, ytm-upsell-dialog-renderer,',
        'ytm-single-column-watch-next-results-renderer, ytm-item-section-renderer,',
        '.watch-below-the-player, ytm-watch-metadata, .player-size-action-bar { display: none !important; }',
        'html, body, ytd-app, ytd-watch-flexy, ytm-app, ytm-watch { background: #000 !important; margin: 0 !important; padding: 0 !important; overflow: hidden !important; height: 100% !important; width: 100% !important; }',
        '#player-container-id, #player, #player-container, #player-container-outer, #player-container-inner,',
        '.player-container, .html5-video-player, #movie_player {',
        '  position: fixed !important; top: 0 !important; left: 0 !important; width: 100vw !important; height: 100vh !important;',
        '  max-width: 100vw !important; max-height: 100vh !important; z-index: 900 !important; background: #000 !important; margin: 0 !important;',
        '}',
        '.html5-video-container, video {',
        '  width: 100vw !important; height: 100vh !important; left: 0 !important; top: 0 !important; object-fit: contain !important; background: #000 !important;',
        '}',
        '.ytp-chrome-bottom { width: calc(100vw - 24px) !important; left: 12px !important; }',
        'ytm-bottom-sheet-renderer, .bottom-sheet-content, .menu-content, ytm-menu-renderer, tp-yt-paper-dialog, .ytm-dialog-container, .ytp-popup {',
        '  z-index: 99999 !important;',
        '}'
      ].join('\n');
      document.head.appendChild(st);
      try { window.scrollTo(0, 0); } catch (e) {}
    }
  }
  window.__ntHideChrome = hideChrome;

  function getMoviePlayer() {
    return document.getElementById('movie_player') || document.querySelector('.html5-video-player');
  }

  function pickMainVideo() {
    var videos = document.querySelectorAll('video');
    if (!videos || videos.length === 0) return null;
    for (var i = 0; i < videos.length; i++) {
      if (videos[i].currentSrc || videos[i].src || videos[i].duration > 0) {
        return videos[i];
      }
    }
    return videos[0];
  }
  window.__ntPickMainVideo = pickMainVideo;

  function applyVolumeToVideo(v, forceMp) {
    if (!v || window.__ntAdPlaying) return;
    try {
      var target = (typeof window.__ntTargetVol === 'number') ? window.__ntTargetVol : 1;
      var shouldMute = !!window.__ntTargetMuted || target <= 0.005;
      var desiredVol = shouldMute ? 0 : Math.max(0, Math.min(1, target));
      if (forceMp) resumeAudioCtx();
      var node = audioNodes.get(v);
      if (node && node.gain && audioCtx) {
        if (Math.abs(node.gain.gain.value - desiredVol) > 0.004 || forceMp) {
          try {
            var now = audioCtx.currentTime;
            node.gain.gain.cancelScheduledValues(now);
            node.gain.gain.setValueAtTime(desiredVol, now);
          } catch (e) {}
          node.gain.gain.value = desiredVol;
        }
        if (v.muted !== shouldMute) v.muted = shouldMute;
      } else {
        if (v.muted !== shouldMute) v.muted = shouldMute;
        if (Math.abs(v.volume - desiredVol) > 0.01) {
          try { v.volume = desiredVol; } catch (e) {}
        }
      }
      var mpVol = Math.round(desiredVol * 100);
      if (forceMp || mpVol !== lastMpVol || shouldMute !== lastMpMuted) {
        var mp = getMoviePlayer();
        if (mp && typeof mp.setVolume === 'function') {
          try {
            if (shouldMute && typeof mp.mute === 'function') mp.mute();
            else if (!shouldMute && typeof mp.unMute === 'function') mp.unMute();
            mp.setVolume(mpVol);
            lastMpVol = mpVol;
            lastMpMuted = shouldMute;
          } catch (e) {}
        }
      }
    } catch (e) {}
  }

  window.__ntApplyVolume = function(tryResumeCtx) {
    var videos = document.querySelectorAll('video');
    for (var i = 0; i < videos.length; i++) {
      applyVolumeToVideo(videos[i], !!tryResumeCtx);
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

  window.__ntSetQuality = function(q) {
    window.__ntTargetQuality = q || 'auto';
    var mp = getMoviePlayer();
    if (!mp) return;
    try {
      if (!q || q === 'auto') {
        if (typeof mp.setPlaybackQualityRange === 'function') mp.setPlaybackQualityRange('tiny', 'highres');
        if (typeof mp.setPlaybackQuality === 'function') mp.setPlaybackQuality('auto');
      } else {
        if (typeof mp.setPlaybackQualityRange === 'function') mp.setPlaybackQualityRange(q, q);
        if (typeof mp.setPlaybackQuality === 'function') mp.setPlaybackQuality(q);
      }
    } catch (e) {}
    reportQualities();
  };

  function reportQualities() {
    if (!window.NTBridge || !window.NTBridge.onQualities) return;
    var mp = getMoviePlayer();
    if (!mp || typeof mp.getAvailableQualityLevels !== 'function') return;
    try {
      var levels = mp.getAvailableQualityLevels() || [];
      var cur = (typeof mp.getPlaybackQuality === 'function') ? (mp.getPlaybackQuality() || 'auto') : 'auto';
      var key = levels.join(',') + '|' + cur;
      if (key !== lastQualitiesKey && levels.length > 0) {
        lastQualitiesKey = key;
        window.NTBridge.onQualities(JSON.stringify(levels), cur);
      }
    } catch (e) {}
  }

  function sendState(v, forcePlaying) {
    if (!v || !window.NTBridge || window.__ntAdPlaying) return;
    try {
      var cur = isFinite(v.currentTime) ? v.currentTime : 0;
      var dur = (isFinite(v.duration) && v.duration > 0) ? v.duration : 0;
      if (cur > 0.2) window.__ntLastGoodTime = cur;
      var playing = (typeof forcePlaying === 'boolean')
        ? forcePlaying
        : (!v.paused && !v.ended);
      var mp = getMoviePlayer();
      var playerState = (mp && typeof mp.getPlayerState === 'function') ? mp.getPlayerState() : -1;
      var buffering = !v.ended && (v.seeking || (playing && (v.readyState < 3 || playerState === 3)));
      if (playing === lastReportedPlaying &&
        buffering === lastReportedBuffering &&
        Math.abs(cur - lastReportedTime) < 0.12 &&
        typeof forcePlaying !== 'boolean') {
        return;
      }
      lastReportedPlaying = playing;
      lastReportedBuffering = buffering;
      lastReportedTime = cur;
      window.NTBridge.onTimeUpdate(cur, dur, playing, buffering);
    } catch (e) {}
  }

  function handleYouTubeAds() {
    var mp = getMoviePlayer();
    var hasAdClass = !!(mp && (mp.classList.contains('ad-showing') || mp.classList.contains('ad-interrupting')));
    var skipBtn = document.querySelector(
      '.ytp-ad-skip-button, .ytp-ad-skip-button-modern, .ytp-skip-ad-button, .ytp-ad-skip-button-slot button, button[id^="skip-button"]'
    );
    if (skipBtn) {
      try { skipBtn.click(); } catch (e) {}
    }
    var dismissOverlay = document.querySelector('.ytp-ad-overlay-close-button');
    if (dismissOverlay) {
      try { dismissOverlay.click(); } catch (e) {}
    }
    if (hasAdClass) {
      var v = pickMainVideo();
      var hasAdUi = !!document.querySelector(
        '.ytp-ad-player-overlay, .ytp-ad-player-overlay-layout, .ytp-ad-duration-remaining, .ytp-ad-preview-container, .ytp-ad-text'
      );
      var adState = (mp && typeof mp.getAdState === 'function') ? mp.getAdState() : -1;
      var dur = (v && isFinite(v.duration)) ? v.duration : 0;
      // Only treat as active ad when duration is short or explicit ad UI/state confirms it,
      // so we never seek to the end of a long main video during a class-toggle race!
      var confirmedShortAd = (adState === 1 || hasAdUi) && dur > 0 && dur <= 240;
      window.__ntAdPlaying = true;
      if (v && confirmedShortAd) {
        try { v.muted = true; } catch (e) {}
        var adKey = (v.currentSrc || '') + '|' + Math.round(dur);
        if (adKey !== lastSkippedAdKey && v.readyState >= 2 && v.currentTime < dur - 0.35) {
          lastSkippedAdKey = adKey;
          try { v.currentTime = Math.max(0, dur - 0.15); } catch (e) {}
        }
        try { if (v.playbackRate < 4) v.playbackRate = 4; } catch (e) {}
      }
      return true;
    }
    if (window.__ntAdPlaying) {
      window.__ntAdPlaying = false;
      lastSkippedAdKey = '';
      lastMpVol = -1;
      lastMpMuted = null;
      window.__ntApplyRate();
      window.__ntApplyVolume(false);
    }
    return false;
  }

  function requestStreamRecovery(reason) {
    if (window.__ntUserPaused || window.__ntAdPlaying) return;
    var v = pickMainVideo();
    var t = Math.max(
      (v && isFinite(v.currentTime) && v.currentTime > 0) ? v.currentTime : 0,
      window.__ntLastGoodTime || 0
    );
    if (window.NTBridge && window.NTBridge.onRequestReload) {
      window.NTBridge.onRequestReload(t);
    }
  }

  function checkStallRecovery(v) {
    if (!v || window.__ntUserPaused || window.__ntAdPlaying || v.ended) {
      window.__ntStallSince = 0;
      return;
    }
    var cur = isFinite(v.currentTime) ? v.currentTime : 0;
    if (v.error) {
      requestStreamRecovery('media_error');
      return;
    }
    var shouldAdvance = !v.paused && v.readyState >= 0;
    if (!shouldAdvance) {
      window.__ntStallSince = 0;
      return;
    }
    if (Math.abs(cur - window.__ntLastStallTime) > 0.15) {
      window.__ntLastStallTime = cur;
      window.__ntStallSince = 0;
      return;
    }
    var now = Date.now();
    if (!window.__ntStallSince) {
      window.__ntStallSince = now;
      return;
    }
    var stalledMs = now - window.__ntStallSince;
    if (stalledMs > 18000 && v.readyState < 2) {
      window.__ntStallSince = 0;
      requestStreamRecovery('stall_timeout');
    } else if (stalledMs > 8000 && v.readyState < 2) {
      var mp = getMoviePlayer();
      if (mp && typeof mp.playVideo === 'function') {
        try { mp.playVideo(); } catch (e) {}
      }
    }
  }

  var lastSubtitlesAppliedKey = '';
  function bindVideo(v) {
    if (!v || boundVideos.has(v)) return;
    boundVideos.add(v);
    lastSubtitlesAppliedKey = '';
    applyVolumeToVideo(v, true);
    window.__ntApplyRate();

    v.addEventListener('loadedmetadata', function() {
      if (window.__ntAdPlaying) return;
      if (window.NTBridge && isFinite(v.duration) && v.duration > 0) {
        window.NTBridge.onReady(v.duration);
      }
      attachGainNode(v);
      applyVolumeToVideo(v, true);
      applySubtitles(true);
      reportQualities();
      sendState(v);
    });
    v.addEventListener('play', function() {
      if (window.__ntAdPlaying) return;
      window.__ntUserPaused = false;
      window.__ntStallSince = 0;
      resumeAudioCtx();
      applyVolumeToVideo(v, true);
      sendState(v, true);
    });
    v.addEventListener('playing', function() {
      if (window.__ntAdPlaying) return;
      window.__ntUserPaused = false;
      window.__ntStallSince = 0;
      resumeAudioCtx();
      attachGainNode(v);
      applyVolumeToVideo(v, true);
      reportQualities();
      sendState(v, true);
    });
    v.addEventListener('error', function() {
      if (window.__ntAdPlaying) return;
      setTimeout(function() {
        var vv = pickMainVideo();
        if (vv && vv.error && !window.__ntUserPaused) {
          requestStreamRecovery('error_event');
        }
      }, 1500);
    });
    v.addEventListener('pause', function() { sendState(v, false); });
    v.addEventListener('ended', function() { sendState(v, false); });
    v.addEventListener('seeked', function() { sendState(v); });
    v.addEventListener('canplay', function() { sendState(v); });
  }

  function onGesture() {
    resumeAudioCtx();
    var main = pickMainVideo();
    if (main) {
      attachGainNode(main);
      applyVolumeToVideo(main, true);
    }
  }
  document.addEventListener('pointerdown', onGesture, true);
  document.addEventListener('touchstart', onGesture, true);
  document.addEventListener('click', onGesture, true);

  function onViewportChange() {
    hideChrome();
    resumeAudioCtx();
    try { window.scrollTo(0, 0); } catch (e) {}
  }
  window.addEventListener('orientationchange', onViewportChange);
  window.addEventListener('resize', onViewportChange);
  document.addEventListener('visibilitychange', function() {
    if (!document.hidden) resumeAudioCtx();
  });
  document.addEventListener('fullscreenchange', function() {
    if (!document.fullscreenElement) {
      resumeAudioCtx();
      hideChrome();
    }
  });

  function applySubtitles(forceModuleCall) {
    var enabled = !!window.__ntSubtitlesEnabled;
    var key = enabled ? '1' : '0';
    var st = document.getElementById('nt-hide-captions');
    if (!enabled) {
      if (!st && document.head) {
        st = document.createElement('style');
        st.id = 'nt-hide-captions';
        st.textContent = [
          '.ytp-caption-window-container, .caption-window, .ytp-caption-segment,',
          '.captions-text, .caption-visual-line, .ytm-caption-window-container,',
          'div[class*="caption-window"] { display: none !important; visibility: hidden !important; opacity: 0 !important; pointer-events: none !important; }'
        ].join('\n');
        document.head.appendChild(st);
      }
      if (forceModuleCall || lastSubtitlesAppliedKey !== key) {
        var videos = document.querySelectorAll('video');
        for (var i = 0; i < videos.length; i++) {
          try {
            var tracks = videos[i].textTracks;
            if (tracks) {
              for (var j = 0; j < tracks.length; j++) {
                tracks[j].mode = 'disabled';
              }
            }
          } catch (e) {}
        }
        var mp = getMoviePlayer();
        if (mp) {
          try { if (typeof mp.unloadModule === 'function') { mp.unloadModule('captions'); mp.unloadModule('cc'); } } catch (e) {}
          try { if (typeof mp.setOption === 'function') mp.setOption('captions', 'track', {}); } catch (e) {}
        }
      }
    } else if (st && st.parentNode) {
      st.parentNode.removeChild(st);
    }
    lastSubtitlesAppliedKey = key;
  }
  window.__ntApplySubtitles = function() { applySubtitles(true); };

  function scanAndSync() {
    hideChrome();
    if (handleYouTubeAds()) return;
    applySubtitles(false);
    var main = pickMainVideo();
    if (main) {
      bindVideo(main);
      if (audioCtx && audioCtx.state === 'suspended' && !main.paused) {
        resumeAudioCtx();
      }
      attachGainNode(main);
      applyVolumeToVideo(main, false);
      checkStallRecovery(main);
      sendState(main);
    }
    reportQualities();
  }

  var observerTimer = null;
  var observer = new MutationObserver(function() {
    if (observerTimer) return;
    observerTimer = setTimeout(function() {
      observerTimer = null;
      scanAndSync();
    }, 350);
  });
  function ensureObserver() {
    if (window.__ntObserverAttached || !document.documentElement) return;
    window.__ntObserverAttached = true;
    observer.observe(document.documentElement, { childList: true, subtree: true });
  }
  window.__ntEnsureObserver = ensureObserver;
  ensureObserver();
  setInterval(scanAndSync, 500);
  scanAndSync();
})();
""".trimIndent()
}

private fun buildAdBlockResponse(host: String, path: String): WebResourceResponse? {
    val isAdHost = host.contains("doubleclick.net") ||
        host.contains("googlesyndication.com") ||
        host.contains("googleadservices.com") ||
        host.contains("adservice.google.") ||
        host.contains("imasdk.googleapis.com")
    val isYouTubeAdApi = host.contains("youtube.com") && (
        path.startsWith("/youtubei/v1/player/ad_break") ||
            path.startsWith("/get_midroll_info")
        )
    val isYouTubeAdTrack = host.contains("youtube.com") && (
        path.startsWith("/pagead/") ||
            path.startsWith("/api/stats/ads") ||
            path.startsWith("/ptracking")
        )
    if (!isAdHost && !isYouTubeAdApi && !isYouTubeAdTrack) return null

    if (isYouTubeAdApi) {
        return WebResourceResponse(
            "application/json",
            "UTF-8",
            200,
            "OK",
            mapOf("Access-Control-Allow-Origin" to "https://www.youtube.com"),
            ByteArrayInputStream("{}".toByteArray(Charsets.UTF_8))
        )
    }
    if (host.contains("imasdk.googleapis.com") || path.endsWith(".js")) {
        return WebResourceResponse(
            "application/javascript",
            "UTF-8",
            200,
            "OK",
            emptyMap(),
            ByteArrayInputStream(ByteArray(0))
        )
    }
    return WebResourceResponse(
        "text/plain",
        "UTF-8",
        204,
        "No Content",
        emptyMap(),
        ByteArrayInputStream(ByteArray(0))
    )
}
