package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.downloads.AudioDownloadManager
import com.example.data.enhancements.EnhancementsService
import com.example.data.model.AppSettings
import com.example.data.model.AppTab
import com.example.data.model.AudioMixSettings
import com.example.data.model.DownloadedAudio
import com.example.data.model.FeedState
import com.example.data.model.OverlayScreen
import com.example.data.model.RydVotes
import com.example.data.model.SearchState
import com.example.data.model.SponsorSegment
import com.example.data.model.SubscribedChannel
import com.example.data.model.SubtitleCue
import com.example.data.model.VideoComment
import com.example.data.model.VideoDetails
import com.example.data.model.VideoItem
import com.example.data.model.VotState
import com.example.data.model.WatchPresentation
import com.example.data.model.YouTubeAccount
import com.example.data.storage.PreferencesStore
import com.example.data.vot.VotApiClient
import com.example.data.youtube.VideoSortOrder
import com.example.data.youtube.VideoSortUtils
import com.example.data.youtube.YouTubeAuthHelper
import com.example.data.youtube.YouTubeMetadataService
import com.example.data.youtube.YouTubeUrlParser
import com.example.player.VotAudioEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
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
    private val enhancements = EnhancementsService(okHttpClient)
    private val downloadManager = AudioDownloadManager(application.applicationContext, okHttpClient)
    val audioEngine = VotAudioEngine()

    val settings: StateFlow<AppSettings> = prefsStore.settingsFlow.stateIn(
        viewModelScope, SharingStarted.Eagerly, AppSettings()
    )
    val history: StateFlow<List<VideoItem>> = prefsStore.historyFlow.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )
    val watchLater: StateFlow<List<VideoItem>> = prefsStore.watchLaterFlow.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )
    val likedVideos: StateFlow<List<VideoItem>> = prefsStore.likedVideosFlow.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )
    val subscriptions: StateFlow<List<SubscribedChannel>> = prefsStore.subscriptionsFlow.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )
    val downloads: StateFlow<List<DownloadedAudio>> = prefsStore.downloadsFlow.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )
    val searchHistory: StateFlow<List<String>> = prefsStore.searchHistoryFlow.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )
    val account: StateFlow<YouTubeAccount> = prefsStore.accountFlow.stateIn(
        viewModelScope, SharingStarted.Eagerly, YouTubeAccount()
    )

    private val _isSyncingAccount = MutableStateFlow(false)
    val isSyncingAccount: StateFlow<Boolean> = _isSyncingAccount.asStateFlow()

    // Navigation & Shell
    private val _selectedTab = MutableStateFlow(AppTab.HOME)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _overlayScreen = MutableStateFlow<OverlayScreen>(OverlayScreen.None)
    val overlayScreen: StateFlow<OverlayScreen> = _overlayScreen.asStateFlow()

    private val _watchPresentation = MutableStateFlow(WatchPresentation.HIDDEN)
    val watchPresentation: StateFlow<WatchPresentation> = _watchPresentation.asStateFlow()

    private val _currentVideo = MutableStateFlow<VideoItem?>(null)
    val currentVideo: StateFlow<VideoItem?> = _currentVideo.asStateFlow()

    // Home Feed
    private val _selectedCategory = MutableStateFlow(HOME_CATEGORIES.first())
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _homeFeedState = MutableStateFlow<FeedState>(FeedState.Loading)
    val homeFeedState: StateFlow<FeedState> = _homeFeedState.asStateFlow()

    // Subscriptions Feed
    private val _subsFeedState = MutableStateFlow<FeedState>(FeedState.Success(emptyList()))
    val subsFeedState: StateFlow<FeedState> = _subsFeedState.asStateFlow()

    // Channel Page
    private val _channelFeedState = MutableStateFlow<FeedState>(FeedState.Loading)
    val channelFeedState: StateFlow<FeedState> = _channelFeedState.asStateFlow()

    private val _channelSortOrder = MutableStateFlow(VideoSortOrder.NEWEST)
    val channelSortOrder: StateFlow<VideoSortOrder> = _channelSortOrder.asStateFlow()

    private var rawChannelVideos: List<VideoItem> = emptyList()

    // Search
    private val _queryInput = MutableStateFlow("")
    val queryInput: StateFlow<String> = _queryInput.asStateFlow()

    private val _suggestions = MutableStateFlow<List<String>>(emptyList())
    val suggestions: StateFlow<List<String>> = _suggestions.asStateFlow()

    private val _searchState = MutableStateFlow<SearchState>(SearchState.Idle)
    val searchState: StateFlow<SearchState> = _searchState.asStateFlow()

    private val _isOpeningUrl = MutableStateFlow(false)
    val isOpeningUrl: StateFlow<Boolean> = _isOpeningUrl.asStateFlow()

    // Watch Metadata & Community Enhancements
    private val _videoDetails = MutableStateFlow<VideoDetails?>(null)
    val videoDetails: StateFlow<VideoDetails?> = _videoDetails.asStateFlow()

    private val _sponsorSegments = MutableStateFlow<List<SponsorSegment>>(emptyList())
    val sponsorSegments: StateFlow<List<SponsorSegment>> = _sponsorSegments.asStateFlow()

    private val _rydVotes = MutableStateFlow<RydVotes?>(null)
    val rydVotes: StateFlow<RydVotes?> = _rydVotes.asStateFlow()

    private val _deArrowTitle = MutableStateFlow<String?>(null)
    val deArrowTitle: StateFlow<String?> = _deArrowTitle.asStateFlow()

    private val _comments = MutableStateFlow<List<VideoComment>>(emptyList())
    val comments: StateFlow<List<VideoComment>> = _comments.asStateFlow()

    private val _isLoadingComments = MutableStateFlow(false)
    val isLoadingComments: StateFlow<Boolean> = _isLoadingComments.asStateFlow()

    // Playback & Toast Notice (e.g. SponsorBlock skipped / Download complete)
    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _pendingSeekSeconds = MutableStateFlow<Double?>(null)
    val pendingSeekSeconds: StateFlow<Double?> = _pendingSeekSeconds.asStateFlow()

    private val _pendingPlayToggle = MutableStateFlow<Boolean?>(null)
    val pendingPlayToggle: StateFlow<Boolean?> = _pendingPlayToggle.asStateFlow()

    // VOT State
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

    private val _isDownloadingAudio = MutableStateFlow(false)
    val isDownloadingAudio: StateFlow<Boolean> = _isDownloadingAudio.asStateFlow()

    private val _currentVideoPosition = MutableStateFlow(0.0)
    val currentVideoPosition: StateFlow<Double> = _currentVideoPosition.asStateFlow()

    private val _currentVideoDuration = MutableStateFlow(0.0)
    val currentVideoDuration: StateFlow<Double> = _currentVideoDuration.asStateFlow()

    private val _isVideoPlaying = MutableStateFlow(false)
    val isVideoPlaying: StateFlow<Boolean> = _isVideoPlaying.asStateFlow()

    private val _availableQualities = MutableStateFlow<List<String>>(emptyList())
    val availableQualities: StateFlow<List<String>> = _availableQualities.asStateFlow()

    private val _selectedQuality = MutableStateFlow("auto")
    val selectedQuality: StateFlow<String> = _selectedQuality.asStateFlow()

    private val _pendingQuality = MutableStateFlow<String?>(null)
    val pendingQuality: StateFlow<String?> = _pendingQuality.asStateFlow()

    private val _isFullscreen = MutableStateFlow(false)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    private val _isCustomFullscreen = MutableStateFlow(false)
    val isCustomFullscreen: StateFlow<Boolean> = _isCustomFullscreen.asStateFlow()

    val effectiveOriginalVolume: StateFlow<Float> = combine(_audioMix, _votState) { mix, state ->
        val votActive = state is VotState.Ready && mix.votEnabled
        if (votActive && mix.smartDucking) {
            mix.duckingLevel.coerceIn(0f, 1f)
        } else {
            mix.originalVolume.coerceIn(0f, 1f)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0.25f)

    private var translationJob: Job? = null
    private var searchJob: Job? = null
    private var suggestJob: Job? = null
    private var detailsJob: Job? = null
    private var lastSkippedSegmentId: String? = null
    private var lastProgressSavedSec: Double = 0.0
    private var syncedSettingsOnce = false

    init {
        viewModelScope.launch {
            settings.collect { s ->
                if (!syncedSettingsOnce) {
                    syncedSettingsOnce = true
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
                    loadHomeFeed()
                }
            }
        }
        viewModelScope.launch {
            subscriptions.collect { list ->
                if (list.isNotEmpty() && _selectedTab.value == AppTab.SUBSCRIPTIONS) {
                    refreshSubscriptionsFeed()
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
        _overlayScreen.value = OverlayScreen.None
        if (tab == AppTab.SUBSCRIPTIONS && subscriptions.value.isNotEmpty()) {
            refreshSubscriptionsFeed()
        }
    }

    fun openSearch() {
        _overlayScreen.value = OverlayScreen.Search
    }

    fun openSettings() {
        _overlayScreen.value = OverlayScreen.Settings
    }

    fun openAccountLogin() {
        if (_watchPresentation.value == WatchPresentation.EXPANDED) {
            _watchPresentation.value = WatchPresentation.MINI
        }
        _overlayScreen.value = OverlayScreen.AccountLogin
    }

    fun onAccountLoginSuccess() {
        _overlayScreen.value = OverlayScreen.None
        showToast("Аккаунт YouTube привязан — синхронизация…")
        syncAccount()
    }

    fun syncAccount() {
        if (!YouTubeAuthHelper.hasSessionCookies()) {
            showToast("Войдите в аккаунт YouTube для синхронизации")
            return
        }
        viewModelScope.launch {
            _isSyncingAccount.value = true
            val profile = youtubeService.fetchAccountProfile()
            if (profile != null) {
                prefsStore.saveAccount(profile)
            }
            val remoteSubs = youtubeService.fetchAccountSubscriptions()
            if (remoteSubs.isNotEmpty()) {
                val existingIds = subscriptions.value.map { it.channelId }.toSet()
                remoteSubs.forEach { ch ->
                    if (ch.channelId !in existingIds) {
                        prefsStore.toggleSubscription(ch)
                    }
                }
            }
            loadHomeFeed()
            refreshSubscriptionsFeed()
            _isSyncingAccount.value = false
            showToast(
                if (remoteSubs.isNotEmpty()) "Синхронизировано каналов: ${remoteSubs.size}"
                else "Профиль и лента YouTube обновлены"
            )
        }
    }

    fun signOutAccount() {
        viewModelScope.launch {
            YouTubeAuthHelper.clearSessionCookies()
            prefsStore.clearAccount()
            showToast("Вы вышли из аккаунта YouTube")
            loadHomeFeed()
            refreshSubscriptionsFeed()
        }
    }

    fun openChannel(channelId: String, name: String, avatarUrl: String) {
        if (channelId.isBlank()) return
        if (_watchPresentation.value == WatchPresentation.EXPANDED) {
            _watchPresentation.value = WatchPresentation.MINI
        }
        _channelSortOrder.value = VideoSortOrder.NEWEST
        rawChannelVideos = emptyList()
        _overlayScreen.value = OverlayScreen.Channel(channelId, name, avatarUrl)
        viewModelScope.launch {
            _channelFeedState.value = FeedState.Loading
            val items = youtubeService.fetchChannelFeed(channelId, name, settings.value.hideShorts)
            if (items.isNotEmpty()) {
                rawChannelVideos = items
                _channelFeedState.value = FeedState.Success(
                    VideoSortUtils.sortVideos(items, _channelSortOrder.value)
                )
            } else {
                youtubeService.searchVideos(name, settings.value.searchInstanceUrl, settings.value.hideShorts)
                    .fold(
                        onSuccess = { found ->
                            val channelMatches = found.filter {
                                (it.channelId.isNotBlank() && it.channelId == channelId) ||
                                    it.channelName.equals(name, ignoreCase = true)
                            }.ifEmpty { found }
                            rawChannelVideos = channelMatches
                            _channelFeedState.value = FeedState.Success(
                                VideoSortUtils.sortVideos(channelMatches, _channelSortOrder.value)
                            )
                        },
                        onFailure = {
                            _channelFeedState.value = FeedState.Error(
                                it.localizedMessage ?: "Не удалось загрузить видео канала"
                            )
                        }
                    )
            }
        }
    }

    fun setChannelSortOrder(order: VideoSortOrder) {
        _channelSortOrder.value = order
        if (rawChannelVideos.isNotEmpty()) {
            _channelFeedState.value = FeedState.Success(
                VideoSortUtils.sortVideos(rawChannelVideos, order)
            )
        }
    }

    fun closeOverlay() {
        _overlayScreen.value = OverlayScreen.None
    }

    fun selectCategory(category: String) {
        _selectedCategory.value = category
        loadHomeFeed(category)
    }

    fun loadHomeFeed(category: String = _selectedCategory.value) {
        viewModelScope.launch {
            _homeFeedState.value = FeedState.Loading
            val query = category.takeIf { it != HOME_CATEGORIES.first() }?.let { categoryToQuery(it) }
            val result = youtubeService.fetchHomeFeed(settings.value.hideShorts, query)
            _homeFeedState.value = result.fold(
                onSuccess = { FeedState.Success(it) },
                onFailure = { FeedState.Error(it.localizedMessage ?: "Не удалось загрузить ленту YouTube") }
            )
        }
    }

    fun refreshSubscriptionsFeed() {
        viewModelScope.launch {
            _subsFeedState.value = FeedState.Loading
            if (YouTubeAuthHelper.hasSessionCookies()) {
                val accountFeed = youtubeService.fetchAccountSubscriptionsFeed(settings.value.hideShorts)
                if (accountFeed.isNotEmpty()) {
                    _subsFeedState.value = FeedState.Success(accountFeed)
                    return@launch
                }
            }
            val subs = subscriptions.value
            if (subs.isEmpty()) {
                _subsFeedState.value = FeedState.Success(emptyList())
                return@launch
            }
            val items = subs.take(15).map { sub ->
                async { youtubeService.fetchChannelFeed(sub.channelId, sub.name, settings.value.hideShorts).take(6) }
            }.awaitAll().flatten()
            _subsFeedState.value = FeedState.Success(
                VideoSortUtils.sortVideos(items, VideoSortOrder.NEWEST)
            )
        }
    }

    fun updateQueryInput(value: String) {
        _queryInput.value = value
        if (value.isBlank()) {
            _suggestions.value = emptyList()
            _searchState.value = SearchState.Idle
            return
        }
        if (YouTubeUrlParser.extractVideoId(value) != null) {
            _suggestions.value = emptyList()
            return
        }
        suggestJob?.cancel()
        suggestJob = viewModelScope.launch {
            delay(220)
            _suggestions.value = youtubeService.fetchSearchSuggestions(value)
        }
    }

    fun submitInput(rawInput: String = _queryInput.value) {
        val text = rawInput.trim()
        if (text.isEmpty()) return
        _suggestions.value = emptyList()

        val videoId = YouTubeUrlParser.extractVideoId(text)
        if (videoId != null) {
            openVideoById(videoId)
            return
        }

        if (YouTubeUrlParser.isLikelyUrl(text)) {
            _searchState.value = SearchState.Error(text, "Не удалось распознать ID видео из ссылки YouTube.")
            return
        }

        viewModelScope.launch { prefsStore.recordSearchQuery(text) }
        searchYouTube(text)
    }

    fun handleIncomingShareText(sharedText: String) {
        val videoId = YouTubeUrlParser.extractVideoId(sharedText) ?: return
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
        detailsJob?.cancel()
        audioEngine.release()
        lastSkippedSegmentId = null
        lastProgressSavedSec = 0.0

        _currentVideo.value = item
        _watchPresentation.value = WatchPresentation.EXPANDED
        _videoDetails.value = null
        _sponsorSegments.value = emptyList()
        _rydVotes.value = null
        _deArrowTitle.value = null
        _comments.value = emptyList()
        _subtitleCues.value = emptyList()
        _currentVideoPosition.value = 0.0
        _currentVideoDuration.value = item.durationSeconds
        _isVideoPlaying.value = false
        _availableQualities.value = emptyList()
        _votState.value = VotState.Idle
        _sourceLang.value = settings.value.defaultSourceLang
        _targetLang.value = settings.value.defaultTargetLang
        _liveVoiceEnabled.value = settings.value.liveVoice

        viewModelScope.launch { prefsStore.recordHistory(item) }

        // Load real details + SponsorBlock + RYD + DeArrow in parallel
        detailsJob = viewModelScope.launch {
            val s = settings.value
            launch {
                val details = youtubeService.fetchVideoDetails(item.videoId, s.hideShorts)
                _videoDetails.value = details
                if (details != null && details.channelName.isNotBlank()) {
                    _currentVideo.update { cur ->
                        cur?.takeIf { it.videoId == item.videoId }?.copy(
                            title = if (cur.title.startsWith("YouTube видео")) details.title.ifBlank { cur.title } else cur.title,
                            channelName = details.channelName,
                            channelId = details.channelId.ifBlank { cur.channelId },
                            channelAvatarUrl = details.channelAvatarUrl.ifBlank { cur.channelAvatarUrl }
                        )
                    }
                }
            }
            if (s.sponsorBlockEnabled) {
                launch { _sponsorSegments.value = enhancements.fetchSponsorSegments(item.videoId) }
            }
            if (s.returnDislikeEnabled) {
                launch { _rydVotes.value = enhancements.fetchDislikeVotes(item.videoId) }
            }
            if (s.deArrowEnabled) {
                launch { _deArrowTitle.value = enhancements.fetchDeArrowTitle(item.videoId) }
            }
        }

        // Check if we already have an offline downloaded VOT track for this video & target language
        val cachedDownload = downloads.value.firstOrNull {
            it.videoId == item.videoId &&
                it.language.equals(_targetLang.value, ignoreCase = true) &&
                File(it.localPath).exists()
        }
        if (cachedDownload != null) {
            _votState.value = VotState.Ready(
                audioUrl = cachedDownload.localPath,
                sourceLanguage = _sourceLang.value.ifBlank { "auto" },
                targetLanguage = cachedDownload.language.lowercase(),
                durationSeconds = item.durationSeconds,
                isLivelyVoice = cachedDownload.isLivelyVoice
            )
            audioEngine.setVolume(if (_audioMix.value.votEnabled) _audioMix.value.translationVolume else 0f)
            audioEngine.setPlaybackSpeed(_audioMix.value.playbackSpeed)
            audioEngine.load(cachedDownload.localPath, 0.0, autoPlay = true)
        } else if (autoStartTranslate) {
            startTranslation(bypassCache = false)
        }
    }

    fun minimizePlayer() {
        if (_isFullscreen.value) {
            _isFullscreen.value = false
            _isCustomFullscreen.value = false
            return
        }
        if (_currentVideo.value != null) {
            _watchPresentation.value = WatchPresentation.MINI
        }
    }

    fun expandPlayer() {
        if (_currentVideo.value != null) {
            _watchPresentation.value = WatchPresentation.EXPANDED
        }
    }

    fun dismissPlayer(navigateToSettings: Boolean = false) {
        _isFullscreen.value = false
        _isCustomFullscreen.value = false
        cancelTranslation()
        detailsJob?.cancel()
        audioEngine.release()
        _currentVideo.value = null
        _watchPresentation.value = WatchPresentation.HIDDEN
        _isVideoPlaying.value = false
        if (navigateToSettings) {
            _overlayScreen.value = OverlayScreen.Settings
        }
    }

    fun loadComments() {
        val cont = _videoDetails.value?.commentsContinuation ?: return
        if (_comments.value.isNotEmpty() || _isLoadingComments.value) return
        viewModelScope.launch {
            _isLoadingComments.value = true
            _comments.value = youtubeService.fetchComments(cont)
            _isLoadingComments.value = false
        }
    }

    fun searchYouTube(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _searchState.value = SearchState.Loading
            val result = youtubeService.searchVideos(
                query = query,
                preferredInstance = settings.value.searchInstanceUrl,
                hideShorts = settings.value.hideShorts
            )
            _searchState.value = result.fold(
                onSuccess = { SearchState.Success(query, it) },
                onFailure = { SearchState.Error(query, it.localizedMessage ?: "Ошибка поиска") }
            )
        }
    }

    fun startTranslation(bypassCache: Boolean = false) {
        val video = _currentVideo.value ?: return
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
                    launch { prefsStore.updateHistoryTranslationLang(video.videoId, dst.uppercase()) }
                    audioEngine.setVolume(if (_audioMix.value.votEnabled) _audioMix.value.translationVolume else 0f)
                    audioEngine.setPlaybackSpeed(_audioMix.value.playbackSpeed)
                    audioEngine.load(
                        audioUrl = state.audioUrl,
                        initialPositionSeconds = _currentVideoPosition.value,
                        autoPlay = _isVideoPlaying.value && _audioMix.value.votEnabled
                    )
                    if (!state.subtitlesUrl.isNullOrBlank()) {
                        launch { _subtitleCues.value = votClient.loadSubtitleCues(state.subtitlesUrl) }
                    }
                }
            }
        }
    }

    fun downloadCurrentVotAudio() {
        val video = _currentVideo.value ?: return
        val ready = _votState.value as? VotState.Ready ?: return
        if (ready.audioUrl.startsWith("/")) {
            showToast("Аудио уже сохранено офлайн")
            return
        }
        if (_isDownloadingAudio.value) return
        viewModelScope.launch {
            _isDownloadingAudio.value = true
            val res = downloadManager.downloadAudio(
                videoId = video.videoId,
                title = _deArrowTitle.value ?: video.title,
                channelName = video.channelName,
                thumbnailUrl = video.thumbnailUrl,
                language = ready.targetLanguage,
                audioUrl = ready.audioUrl,
                isLivelyVoice = ready.isLivelyVoice
            )
            _isDownloadingAudio.value = false
            res.onSuccess {
                prefsStore.addDownload(it)
                showToast("VOT-озвучка сохранена в «Загрузки»")
            }.onFailure {
                showToast("Ошибка скачивания: ${it.localizedMessage}")
            }
        }
    }

    fun deleteDownload(item: DownloadedAudio) {
        viewModelScope.launch {
            downloadManager.deleteFile(item.localPath)
            prefsStore.removeDownload(item.videoId, item.language)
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

    fun onPlayerTimeUpdate(
        currentSeconds: Double,
        durationSeconds: Double,
        playing: Boolean,
        isBuffering: Boolean = false
    ) {
        _currentVideoPosition.value = currentSeconds
        if (durationSeconds > 1.0) _currentVideoDuration.value = durationSeconds
        _isVideoPlaying.value = playing

        // SponsorBlock auto-skip
        if (playing && !isBuffering && settings.value.sponsorBlockEnabled && _sponsorSegments.value.isNotEmpty()) {
            val hit = _sponsorSegments.value.firstOrNull {
                currentSeconds >= it.startSeconds && currentSeconds < (it.endSeconds - 0.5)
            }
            if (hit != null && hit.uuid != lastSkippedSegmentId) {
                lastSkippedSegmentId = hit.uuid
                seekPlayer(hit.endSeconds, isSponsorSkip = true)
                showToast("SponsorBlock: пропущено (${hit.categoryLabelRu})")
            }
        }

        // Persist watched progress bar every ~8s
        val vid = _currentVideo.value?.videoId
        if (vid != null && durationSeconds > 10.0 && kotlin.math.abs(currentSeconds - lastProgressSavedSec) > 8.0) {
            lastProgressSavedSec = currentSeconds
            viewModelScope.launch {
                prefsStore.updateHistoryProgress(vid, (currentSeconds / durationSeconds).toFloat())
            }
        }

        // Sync VOT audio engine — pause VOT while video is actively buffering so audio never runs ahead over a spinner
        val mix = _audioMix.value
        if (_votState.value is VotState.Ready && mix.votEnabled) {
            if (isBuffering) {
                audioEngine.syncTo(currentSeconds, false)
            } else {
                audioEngine.syncTo(currentSeconds, playing)
            }
        } else {
            audioEngine.pause()
        }
    }

    fun seekPlayer(seconds: Double, isSponsorSkip: Boolean = false) {
        val target = seconds.coerceAtLeast(0.0)
        if (!isSponsorSkip) {
            val stillInSkipped = _sponsorSegments.value.firstOrNull {
                it.uuid == lastSkippedSegmentId && target >= it.startSeconds && target < it.endSeconds
            }
            if (stillInSkipped == null) {
                lastSkippedSegmentId = null
            }
        }
        _currentVideoPosition.value = target
        _pendingSeekSeconds.value = target
        // Pause VOT at target until the video reports it has buffered the new frame
        audioEngine.syncTo(target, false)
    }

    fun consumePendingSeek() {
        _pendingSeekSeconds.value = null
    }

    fun togglePlayPause() {
        val next = !_isVideoPlaying.value
        _pendingPlayToggle.value = next
        _isVideoPlaying.value = next
        if (!next) audioEngine.pause()
    }

    fun consumePendingPlayToggle() {
        _pendingPlayToggle.value = null
    }

    fun toggleWatchLater(item: VideoItem) {
        viewModelScope.launch {
            val added = prefsStore.toggleWatchLater(item)
            showToast(if (added) "Добавлено в «Смотреть позже»" else "Удалено из «Смотреть позже»")
        }
    }

    fun toggleLiked(item: VideoItem) {
        viewModelScope.launch {
            val liked = prefsStore.toggleLiked(item)
            showToast(if (liked) "Добавлено в «Понравившиеся»" else "Оценка снята")
        }
    }

    fun toggleSubscribe(channelId: String, name: String, avatarUrl: String) {
        if (channelId.isBlank()) return
        viewModelScope.launch {
            val sub = prefsStore.toggleSubscription(
                SubscribedChannel(channelId = channelId, name = name, avatarUrl = avatarUrl)
            )
            showToast(if (sub) "Вы подписались на $name" else "Подписка отменена")
        }
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun setOriginalVolume(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        _audioMix.update { mix ->
            val votActive = _votState.value is VotState.Ready && mix.votEnabled
            if (votActive && mix.smartDucking) {
                // Keep slider immediately responsive even while Smart Ducking is active
                mix.copy(originalVolume = clamped, duckingLevel = clamped)
            } else {
                mix.copy(originalVolume = clamped)
            }
        }
    }

    fun setTranslationVolume(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        _audioMix.update { it.copy(translationVolume = clamped) }
        if (_audioMix.value.votEnabled) audioEngine.setVolume(clamped)
    }

    fun setSmartDucking(enabled: Boolean) {
        val defaultDuck = settings.value.duckingLevel
        _audioMix.update { mix ->
            mix.copy(
                smartDucking = enabled,
                duckingLevel = if (enabled) defaultDuck else mix.originalVolume
            )
        }
    }

    fun onQualitiesUpdated(qualities: List<String>, activeQuality: String) {
        if (qualities.isNotEmpty()) {
            _availableQualities.value = qualities
        }
        if (activeQuality.isNotBlank() && _selectedQuality.value == "auto") {
            // Preserve user's explicit selection; just expose available list
        }
    }

    fun selectVideoQuality(qualityCode: String) {
        _selectedQuality.value = qualityCode
        _pendingQuality.value = qualityCode
    }

    fun consumePendingQuality() {
        _pendingQuality.value = null
    }

    fun setFullscreen(fullscreen: Boolean, isCustomView: Boolean = false) {
        _isFullscreen.value = fullscreen
        _isCustomFullscreen.value = fullscreen && isCustomView
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 2.0f)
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
        viewModelScope.launch {
            prefsStore.saveSettings(settings.value.copy(liveVoice = enabled))
        }
    }

    fun setAudioProxyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.saveSettings(settings.value.copy(audioProxyEnabled = enabled))
            showToast(
                if (enabled) "Прокси аудиопотока включён"
                else "Прокси аудиопотока выключен"
            )
        }
    }

    fun persistMixVolumes() {
        val mix = _audioMix.value
        viewModelScope.launch {
            prefsStore.saveSettings(
                settings.value.copy(
                    originalVolume = mix.originalVolume,
                    duckingLevel = mix.duckingLevel,
                    translationVolume = mix.translationVolume
                )
            )
        }
    }

    fun setThemeMode(mode: com.example.data.model.ThemeMode) {
        viewModelScope.launch {
            prefsStore.saveSettings(settings.value.copy(themeMode = mode))
        }
    }

    fun setEnhancementFlags(
        sponsorBlock: Boolean = settings.value.sponsorBlockEnabled,
        returnDislike: Boolean = settings.value.returnDislikeEnabled,
        deArrow: Boolean = settings.value.deArrowEnabled,
        hideShorts: Boolean = settings.value.hideShorts
    ) {
        viewModelScope.launch {
            prefsStore.saveSettings(
                settings.value.copy(
                    sponsorBlockEnabled = sponsorBlock,
                    returnDislikeEnabled = returnDislike,
                    deArrowEnabled = deArrow,
                    hideShorts = hideShorts
                )
            )
            val vid = _currentVideo.value?.videoId
            if (vid != null) {
                if (!sponsorBlock) _sponsorSegments.value = emptyList()
                else if (_sponsorSegments.value.isEmpty()) {
                    launch { _sponsorSegments.value = enhancements.fetchSponsorSegments(vid) }
                }
                if (!returnDislike) _rydVotes.value = null
                else if (_rydVotes.value == null) {
                    launch { _rydVotes.value = enhancements.fetchDislikeVotes(vid) }
                }
                if (!deArrow) _deArrowTitle.value = null
                else if (_deArrowTitle.value == null) {
                    launch { _deArrowTitle.value = enhancements.fetchDeArrowTitle(vid) }
                }
            }
        }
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
        viewModelScope.launch { prefsStore.clearHistory() }
    }

    fun removeSearchQuery(query: String) {
        viewModelScope.launch { prefsStore.removeSearchQuery(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { prefsStore.clearSearchHistory() }
    }

    private fun categoryToQuery(cat: String): String = when (cat) {
        "Технологии" -> "technology review gadget 2026"
        "Наука" -> "science documentary space physics"
        "Игры" -> "gaming review playthrough"
        "Кино" -> "film essay cinema breakdown"
        "Подкасты" -> "podcast interview long"
        "Музыка" -> "live music session acoustic"
        else -> cat
    }

    override fun onCleared() {
        super.onCleared()
        translationJob?.cancel()
        searchJob?.cancel()
        suggestJob?.cancel()
        detailsJob?.cancel()
        audioEngine.release()
    }

    companion object {
        val HOME_CATEGORIES = listOf("Все", "Технологии", "Наука", "Игры", "Кино", "Подкасты", "Музыка")
    }
}
