package com.example.player

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * Plays the translated VOT audio stream synchronized with the YouTube IFrame player.
 * Handles async preparation, playback speed matching, volume control, and drift correction.
 */
class VotAudioEngine {

    private var mediaPlayer: MediaPlayer? = null
    private var preparedUrl: String? = null
    private var isPrepared = false
    private var shouldPlayWhenReady = false
    private var pendingSeekMs: Int = 0
    private var currentVolume: Float = 1.0f
    private var currentSpeed: Float = 1.0f

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun load(audioUrl: String, initialPositionSeconds: Double, autoPlay: Boolean) {
        if (audioUrl.isBlank()) return
        if (preparedUrl == audioUrl && isPrepared) {
            syncTo(initialPositionSeconds, autoPlay)
            return
        }

        release()
        preparedUrl = audioUrl
        shouldPlayWhenReady = autoPlay
        pendingSeekMs = (initialPositionSeconds * 1000.0).toInt().coerceAtLeast(0)
        _isBuffering.value = true
        _isReady.value = false
        _error.value = null

        val player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            setOnPreparedListener { mp ->
                isPrepared = true
                _isBuffering.value = false
                _isReady.value = true
                mp.setVolume(currentVolume, currentVolume)
                if (pendingSeekMs > 0 && pendingSeekMs < mp.duration) {
                    mp.seekTo(pendingSeekMs)
                }
                if (shouldPlayWhenReady) {
                    runCatching { mp.start() }
                    if (abs(currentSpeed - 1.0f) > 0.02f) {
                        applySpeed(mp, currentSpeed)
                    }
                    _isPlaying.value = mp.isPlaying
                }
            }
            setOnInfoListener { _, what, _ ->
                when (what) {
                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> _isBuffering.value = true
                    MediaPlayer.MEDIA_INFO_BUFFERING_END -> _isBuffering.value = false
                }
                false
            }
            setOnCompletionListener {
                _isPlaying.value = false
            }
            setOnErrorListener { _, what, extra ->
                _isBuffering.value = false
                _isPlaying.value = false
                _error.value = "Ошибка аудиопотока VOT (code=$what, extra=$extra)"
                true
            }
        }

        mediaPlayer = player
        runCatching {
            player.setDataSource(audioUrl)
            player.prepareAsync()
        }.onFailure { err ->
            _isBuffering.value = false
            _error.value = "Не удалось загрузить аудиопоток: ${err.localizedMessage}"
        }
    }

    fun setVolume(volume: Float) {
        currentVolume = volume.coerceIn(0f, 1f)
        runCatching { mediaPlayer?.setVolume(currentVolume, currentVolume) }
    }

    fun setPlaybackSpeed(speed: Float) {
        currentSpeed = speed.coerceIn(0.5f, 2.5f)
        val mp = mediaPlayer ?: return
        if (isPrepared) applySpeed(mp, currentSpeed)
    }

    private fun applySpeed(mp: MediaPlayer, speed: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val params = PlaybackParams().apply { this.speed = speed }
                mp.playbackParams = params
            }
        }
    }

    fun syncTo(videoPositionSeconds: Double, videoPlaying: Boolean) {
        val mp = mediaPlayer ?: return
        shouldPlayWhenReady = videoPlaying
        val targetMs = (videoPositionSeconds * 1000.0).toInt().coerceAtLeast(0)

        if (!isPrepared) {
            pendingSeekMs = targetMs
            return
        }

        runCatching {
            if (!videoPlaying) {
                if (mp.isPlaying) {
                    mp.pause()
                }
                _isPlaying.value = false
                val durationMs = mp.duration
                if (durationMs <= 0 || targetMs < durationMs) {
                    if (abs(mp.currentPosition - targetMs) > 350) {
                        mp.seekTo(targetMs)
                    }
                }
                return
            }

            val durationMs = mp.duration
            if (durationMs > 0 && targetMs >= durationMs) {
                if (mp.isPlaying) {
                    mp.pause()
                    _isPlaying.value = false
                }
                return
            }

            val driftMs = abs(mp.currentPosition - targetMs)
            if (driftMs > 350) {
                mp.seekTo(targetMs)
            }

            if (!mp.isPlaying) {
                mp.start()
                applySpeed(mp, currentSpeed)
            }
            _isPlaying.value = true
        }
    }

    fun pause() {
        shouldPlayWhenReady = false
        val mp = mediaPlayer ?: return
        if (isPrepared && mp.isPlaying) {
            runCatching { mp.pause() }
        }
        _isPlaying.value = false
    }

    fun seekTo(seconds: Double) {
        val targetMs = (seconds * 1000.0).toInt().coerceAtLeast(0)
        pendingSeekMs = targetMs
        val mp = mediaPlayer ?: return
        if (isPrepared) {
            runCatching {
                if (mp.duration <= 0 || targetMs < mp.duration) {
                    mp.seekTo(targetMs)
                }
            }
        }
    }

    fun release() {
        isPrepared = false
        preparedUrl = null
        shouldPlayWhenReady = false
        _isBuffering.value = false
        _isReady.value = false
        _isPlaying.value = false
        _error.value = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.reset()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }
}
