package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ActiveScreen
import com.example.data.model.AppSettings
import com.example.data.model.AppTab
import com.example.data.model.AudioMixSettings
import com.example.data.model.SearchState
import com.example.data.model.SubtitleCue
import com.example.data.model.VideoItem
import com.example.data.model.VotState
import com.example.data.storage.PreferencesStore
import com.example.data.vot.VotApiClient
import com.example.data.youtube.YouTubeMetadataService
import com.example.data.youtube.YouTubeUrlParser
import com.example.player.VotAudioEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val prefsStore = PreferencesStore(application.applicationContext)
    private val votClient = VotApiClient(okHttpClient)
    private val youtubeService = YouTubeMetadataService(okHttpClient)
    val audioEngine = VotAudioEngine()

    val settings: StateFlow<AppSettings> = prefsStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings()
    )

    val history: StateFlow<List<VideoItem>> = prefsStore.historyFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    private val _selectedTab = MutableStateFlow(AppTab.HOME)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _activeScreen = MutableStateFlow<ActiveScreen>(ActiveScreen.Main)
    val activeScreen: StateFlow<ActiveScreen> = _activeScreen.asStateFlow()

    private val _queryInput = MutableStateFlow("")
    val queryInput: StateFlow<String> = _queryInput.asStateFlow()

    private val _searchState = MutableStateFlow<SearchState>(SearchState.Idle)
    val searchState: StateFlow<SearchState> = _searchState.asStateFlow()

    private val _votState = MutableStateFlow<VotState>(VotState.Idle)
    val votState: StateFlow<VotState> = _votState.asStateFlow()

    private val _audioMix = MutableStateFlow(AudioMixSettings())
    val audioMix: StateFlow<AudioMixSettings> = _audioMix.asStateFlow()

    private val _sourceLang = MutableStateFlow("")
    val sourceLang: StateFlow<String> = _sourceLang.asStateFlow()

    private val _targetLang = MutableStateFlow("ru")
    val targetLang: StateFlow<String> = _targetLang.asStateFlow()

    private val _liveVoiceEnabled = MutableStateFlow(false)
    val liveVoiceEnabled: StateFlow<Boolean> = _liveVoiceEnabled.asStateFlow()

    private val _subtitleCues = MutableStateFlow<List<SubtitleCue>>(emptyList())
    val subtitleCues: StateFlow<List<SubtitleCue>> = _subtitleCues.asStateFlow()

    private val _currentVideoPosition = MutableStateFlow(0.0)
    val currentVideoPosition: StateFlow<Double> = _currentVideoPosition.asStateFlow()

    private val _currentVideoDuration = MutableStateFlow(0.0)
    val currentVideoDuration: StateFlow<Double> = _currentVideoDuration.asStateFlow()

    private val _isVideoPlaying = MutableStateFlow(false)
    val isVideoPlaying: StateFlow<Boolean> = _isVideoPlaying.asStateFlow()

    private val _embedErrorCode = MutableStateFlow<Int?>(null)
    val embedErrorCode: StateFlow<Int?> = _embedErrorCode.asStateFlow()

    private val _isOpeningUrl = MutableStateFlow(false)
    val isOpeningUrl: StateFlow<Boolean> = _isOpeningUrl.asStateFlow()

    private var translationJob: Job? = null
    private var searchJob: Job? = null
    private var syncedFromSettingsOnce = false

    init {
        viewModelScope.launch {
            settings.collect { s ->
                if (!syncedFromSettingsOnce) {
                    syncedFromSettingsOnce = true
                    _sourceLang.value = s.defaultSourceLang
                    _targetLang.value = s.defaultTargetLang
                    _liveVoiceEnabled.value = s.liveVoice
                    _audioMix.update {
                        it.copy(
                            originalVolume = s.originalVolume,
                            translationVolume = s.translationVolume,
                            smartDucking = s.smartDucking,
                            duckingLevel = s.duckingLevel
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun updateQueryInput(value: String) {
        _queryInput.value = value
        if (value.isBlank() && _searchState.value !is SearchState.Idle) {
            _searchState.value = SearchState.Idle
        }
    }

    fun submitInput(rawInput: String = _queryInput.value) {
        val text = rawInput.trim()
        if (text.isEmpty()) return

        val videoId = YouTubeUrlParser.extractVideoId(text)
        if (videoId != null) {
            openVideoById(videoId)
            return
        }

        if (YouTubeUrlParser.isLikelyUrl(text)) {
            _searchState.value = SearchState.Error(
                query = text,
                message = "Не удалось распознать ID видео из ссылки. Проверьте URL YouTube."
            )
            return
        }

        searchYouTube(text)
    }

    fun handleIncomingShareText(sharedText: String) {
        val videoId = YouTubeUrlParser.extractVideoId(sharedText) ?: return
        _queryInput.value = sharedText.trim()
        openVideoById(videoId, forceAutoTranslate = settings.value.autoTranslate)
    }

    private fun openVideoById(videoId: String, forceAutoTranslate: Boolean = false) {
        viewModelScope.launch {
            _isOpeningUrl.value = true
            val meta = youtubeService.fetchVideoMetadata(videoId)
            _isOpeningUrl.value = false
            openVideo(meta, autoStartTranslate = forceAutoTranslate || settings.value.autoTranslate)
        }
    }

    fun openVideo(item: VideoItem, autoStartTranslate: Boolean = settings.value.autoTranslate) {
        cancelTranslation()
        audioEngine.release()
        _subtitleCues.value = emptyList()
        _currentVideoPosition.value = 0.0
        _currentVideoDuration.value = item.durationSeconds
        _isVideoPlaying.value = false
        _embedErrorCode.value = null
        _votState.value = VotState.Idle
        _sourceLang.value = settings.value.defaultSourceLang
        _targetLang.value = settings.value.defaultTargetLang
        _liveVoiceEnabled.value = settings.value.liveVoice
        _activeScreen.value = ActiveScreen.Player(item, autoStartTranslate)

        viewModelScope.launch {
            prefsStore.recordHistory(item)
        }

        if (autoStartTranslate) {
            startTranslation(bypassCache = false)
        }
    }

    fun closePlayer(navigateToSettings: Boolean = false) {
        cancelTranslation()
        audioEngine.release()
        _activeScreen.value = ActiveScreen.Main
        if (navigateToSettings) {
            _selectedTab.value = AppTab.SETTINGS
        }
    }

    fun searchYouTube(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _searchState.value = SearchState.Loading
            val result = youtubeService.searchVideos(query, settings.value.searchInstanceUrl)
            result.onSuccess { items ->
                _searchState.value = SearchState.Success(query = query, items = items)
            }.onFailure { err ->
                _searchState.value = SearchState.Error(
                    query = query,
                    message = err.localizedMessage ?: "Не удалось выполнить поиск"
                )
            }
        }
    }

    fun startTranslation(bypassCache: Boolean = false) {
        val playerScreen = _activeScreen.value as? ActiveScreen.Player ?: return
        val video = playerScreen.video
        cancelTranslation()
        _subtitleCues.value = emptyList()

        val currentSettings = settings.value
        val src = _sourceLang.value
        val dst = _targetLang.value.ifBlank { "ru" }
        val duration = _currentVideoDuration.value.takeIf { it > 1.0 } ?: video.durationSeconds

        translationJob = viewModelScope.launch {
            votClient.translateVideoFlow(
                videoUrl = video.youtubeUrl,
                videoTitle = video.title,
                durationSeconds = duration,
                sourceLanguage = src,
                targetLanguage = dst,
                useLivelyVoice = _liveVoiceEnabled.value,
                bypassCache = bypassCache,
                settings = currentSettings
            ).collect { state ->
                _votState.value = state
                if (state is VotState.Ready) {
                    viewModelScope.launch {
                        prefsStore.updateHistoryTranslationLang(video.videoId, dst.uppercase())
                    }
                    audioEngine.setVolume(if (_audioMix.value.votEnabled) _audioMix.value.translationVolume else 0f)
                    audioEngine.setPlaybackSpeed(_audioMix.value.playbackSpeed)
                    audioEngine.load(
                        audioUrl = state.audioUrl,
                        initialPositionSeconds = _currentVideoPosition.value,
                        autoPlay = _isVideoPlaying.value && _audioMix.value.votEnabled
                    )
                    if (!state.subtitlesUrl.isNullOrBlank()) {
                        launch {
                            val cues = votClient.loadSubtitleCues(state.subtitlesUrl)
                            _subtitleCues.value = cues
                        }
                    }
                }
            }
        }
    }

    fun cancelTranslation() {
        translationJob?.cancel()
        translationJob = null
        if (_votState.value is VotState.CreatingSession ||
            _votState.value is VotState.Requesting ||
            _votState.value is VotState.Waiting
        ) {
            _votState.value = VotState.Idle
        }
    }

    fun onPlayerReady(durationSeconds: Double) {
        if (durationSeconds > 1.0) {
            _currentVideoDuration.value = durationSeconds
        }
    }

    fun onPlayerTimeUpdate(currentSeconds: Double, durationSeconds: Double, playing: Boolean) {
        _currentVideoPosition.value = currentSeconds
        if (durationSeconds > 1.0) {
            _currentVideoDuration.value = durationSeconds
        }
        _isVideoPlaying.value = playing

        val mix = _audioMix.value
        val votReady = _votState.value is VotState.Ready
        if (votReady && mix.votEnabled) {
            audioEngine.syncTo(currentSeconds, playing)
        } else {
            audioEngine.pause()
        }
    }

    fun onEmbedError(code: Int) {
        _embedErrorCode.value = code
    }

    val effectiveOriginalVolume: StateFlow<Float> = combine(_audioMix, _votState) { mix, state ->
        val votActive = state is VotState.Ready && mix.votEnabled
        if (votActive && mix.smartDucking) {
            minOf(mix.originalVolume, mix.duckingLevel)
        } else {
            mix.originalVolume
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = 1.0f
    )

    fun setOriginalVolume(value: Float) {
        _audioMix.update { it.copy(originalVolume = value.coerceIn(0f, 1f)) }
    }

    fun setTranslationVolume(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        _audioMix.update { it.copy(translationVolume = clamped) }
        if (_audioMix.value.votEnabled) {
            audioEngine.setVolume(clamped)
        }
    }

    fun setSmartDucking(enabled: Boolean) {
        _audioMix.update { it.copy(smartDucking = enabled) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _audioMix.update { it.copy(playbackSpeed = clamped) }
        audioEngine.setPlaybackSpeed(clamped)
    }

    fun setVotEnabled(enabled: Boolean) {
        _audioMix.update { it.copy(votEnabled = enabled) }
        if (enabled && _votState.value is VotState.Ready) {
            audioEngine.setVolume(_audioMix.value.translationVolume)
            audioEngine.syncTo(_currentVideoPosition.value, _isVideoPlaying.value)
        } else {
            audioEngine.pause()
        }
    }

    fun setSubtitlesEnabled(enabled: Boolean) {
        _audioMix.update { it.copy(subtitlesEnabled = enabled) }
    }

    fun setSourceLanguage(code: String) {
        _sourceLang.value = code
    }

    fun setTargetLanguage(code: String) {
        _targetLang.value = code
    }

    fun setLiveVoice(enabled: Boolean) {
        _liveVoiceEnabled.value = enabled
    }

    fun saveSettings(updated: AppSettings) {
        viewModelScope.launch {
            prefsStore.saveSettings(updated)
            _sourceLang.value = updated.defaultSourceLang
            _targetLang.value = updated.defaultTargetLang
            _liveVoiceEnabled.value = updated.liveVoice
            _audioMix.update {
                it.copy(
                    originalVolume = updated.originalVolume,
                    translationVolume = updated.translationVolume,
                    smartDucking = updated.smartDucking,
                    duckingLevel = updated.duckingLevel
                )
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            prefsStore.clearHistory()
        }
    }

    override fun onCleared() {
        super.onCleared()
        translationJob?.cancel()
        searchJob?.cancel()
        audioEngine.release()
    }
}
