package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppTab
import com.example.data.model.OverlayScreen
import com.example.data.model.VideoItem
import com.example.data.model.VotState
import com.example.data.model.WatchPresentation
import com.example.ui.MainViewModel
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.VotControlBottomSheet
import com.example.ui.components.VotOverlayButton
import com.example.ui.components.formatDuration
import com.example.ui.player.YouTubePlayerController
import com.example.ui.player.YouTubeWebPlayer
import com.example.ui.screens.AccountLoginScreen
import com.example.ui.screens.ChannelScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubscriptionsScreen
import com.example.ui.theme.NewTubeVotTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShareIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            NewTubeVotTheme(themeMode = settings.themeMode) {
                NewTubeVotApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            if (shared.isNotBlank()) {
                viewModel.handleIncomingShareText(shared)
            }
        }
    }
}

private data class NavTabMeta(
    val tab: AppTab,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_TABS = listOf(
    NavTabMeta(AppTab.HOME, "Главная", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home_item"),
    NavTabMeta(AppTab.SUBSCRIPTIONS, "Подписки", Icons.Rounded.Subscriptions, Icons.Outlined.Subscriptions, "nav_subs_item"),
    NavTabMeta(AppTab.DOWNLOADS, "Загрузки", Icons.Rounded.DownloadDone, Icons.Outlined.DownloadDone, "nav_downloads_item"),
    NavTabMeta(AppTab.LIBRARY, "Библиотека", Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary, "nav_library_item")
)

@Composable
private fun NewTubeVotApp(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val overlayScreen by viewModel.overlayScreen.collectAsStateWithLifecycle()
    val watchPresentation by viewModel.watchPresentation.collectAsStateWithLifecycle()
    val currentVideo by viewModel.currentVideo.collectAsStateWithLifecycle()

    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val homeFeedState by viewModel.homeFeedState.collectAsStateWithLifecycle()
    val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
    val subsFeedState by viewModel.subsFeedState.collectAsStateWithLifecycle()
    val channelFeedState by viewModel.channelFeedState.collectAsStateWithLifecycle()
    val channelSortOrder by viewModel.channelSortOrder.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val watchLater by viewModel.watchLater.collectAsStateWithLifecycle()
    val likedVideos by viewModel.likedVideos.collectAsStateWithLifecycle()

    val query by viewModel.queryInput.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val isOpeningUrl by viewModel.isOpeningUrl.collectAsStateWithLifecycle()

    val videoDetails by viewModel.videoDetails.collectAsStateWithLifecycle()
    val sponsorSegments by viewModel.sponsorSegments.collectAsStateWithLifecycle()
    val rydVotes by viewModel.rydVotes.collectAsStateWithLifecycle()
    val deArrowTitle by viewModel.deArrowTitle.collectAsStateWithLifecycle()
    val comments by viewModel.comments.collectAsStateWithLifecycle()
    val isLoadingComments by viewModel.isLoadingComments.collectAsStateWithLifecycle()
    val isDownloadingAudio by viewModel.isDownloadingAudio.collectAsStateWithLifecycle()

    val votState by viewModel.votState.collectAsStateWithLifecycle()
    val audioMix by viewModel.audioMix.collectAsStateWithLifecycle()
    val effectiveOriginalVolume by viewModel.effectiveOriginalVolume.collectAsStateWithLifecycle()
    val sourceLang by viewModel.sourceLang.collectAsStateWithLifecycle()
    val targetLang by viewModel.targetLang.collectAsStateWithLifecycle()
    val liveVoice by viewModel.liveVoiceEnabled.collectAsStateWithLifecycle()
    val subtitleCues by viewModel.subtitleCues.collectAsStateWithLifecycle()
    val currentPosition by viewModel.currentVideoPosition.collectAsStateWithLifecycle()
    val currentDuration by viewModel.currentVideoDuration.collectAsStateWithLifecycle()
    val isVideoPlaying by viewModel.isVideoPlaying.collectAsStateWithLifecycle()
    val pendingSeek by viewModel.pendingSeekSeconds.collectAsStateWithLifecycle()
    val pendingPlayToggle by viewModel.pendingPlayToggle.collectAsStateWithLifecycle()
    val availableQualities by viewModel.availableQualities.collectAsStateWithLifecycle()
    val selectedQuality by viewModel.selectedQuality.collectAsStateWithLifecycle()
    val pendingQuality by viewModel.pendingQuality.collectAsStateWithLifecycle()
    val isFullscreen by viewModel.isFullscreen.collectAsStateWithLifecycle()
    val isCustomFullscreen by viewModel.isCustomFullscreen.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    val isSyncingAccount by viewModel.isSyncingAccount.collectAsStateWithLifecycle()

    val audioBuffering by viewModel.audioEngine.isBuffering.collectAsStateWithLifecycle()
    val audioPlaying by viewModel.audioEngine.isPlaying.collectAsStateWithLifecycle()
    val audioError by viewModel.audioEngine.error.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val playerController = remember { YouTubePlayerController() }
    var topInsetPadding by remember { mutableStateOf(0.dp) }
    var showVotSheet by remember { mutableStateOf(false) }

    val onVotShortClick: () -> Unit = {
        when (votState) {
            is VotState.Idle, is VotState.Error -> viewModel.startTranslation(false)
            is VotState.CreatingSession, is VotState.Requesting, is VotState.Waiting -> viewModel.cancelTranslation()
            is VotState.Ready -> viewModel.setVotEnabled(!audioMix.votEnabled)
        }
    }

    LaunchedEffect(currentVideo == null) {
        if (currentVideo == null) showVotSheet = false
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    // Intercept Back press while in fullscreen to exit cleanly instead of closing the player
    BackHandler(enabled = isFullscreen) {
        playerController.exitFullscreen()
        viewModel.setFullscreen(false)
    }

    val isExpanded = watchPresentation == WatchPresentation.EXPANDED && currentVideo != null
    val isMini = watchPresentation == WatchPresentation.MINI && currentVideo != null
    val showBottomChrome = !isExpanded && !isFullscreen &&
        overlayScreen !is OverlayScreen.Search &&
        overlayScreen !is OverlayScreen.Settings &&
        overlayScreen !is OverlayScreen.AccountLogin

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 680.dp && !isExpanded && !isFullscreen

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!isExpanded && !isFullscreen && !useRail) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (isMini && currentVideo != null) {
                                val v = currentVideo!!
                                val progress = if (currentDuration > 1.0) {
                                    (currentPosition / currentDuration).toFloat().coerceIn(0f, 1f)
                                } else 0f
                                MiniPlayerBar(
                                    video = v,
                                    isPlaying = isVideoPlaying,
                                    votActive = votState is VotState.Ready && audioMix.votEnabled,
                                    progress = progress,
                                    onExpand = viewModel::expandPlayer,
                                    onTogglePlay = viewModel::togglePlayPause,
                                    onDismiss = { viewModel.dismissPlayer() }
                                )
                            }
                            if (showBottomChrome) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 0.dp
                                ) {
                                    NAV_TABS.forEach { meta ->
                                        val selected = overlayScreen is OverlayScreen.None && selectedTab == meta.tab
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { viewModel.selectTab(meta.tab) },
                                            icon = {
                                                Icon(
                                                    imageVector = if (selected) meta.selectedIcon else meta.unselectedIcon,
                                                    contentDescription = meta.label
                                                )
                                            },
                                            label = { Text(meta.label, maxLines = 1) },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                                selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                                indicatorColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                            ),
                                            modifier = Modifier.testTag(meta.testTag)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                topInsetPadding = innerPadding.calculateTopPadding()

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (useRail && showBottomChrome) {
                            NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                                NAV_TABS.forEach { meta ->
                                    val selected = overlayScreen is OverlayScreen.None && selectedTab == meta.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.selectTab(meta.tab) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) meta.selectedIcon else meta.unselectedIcon,
                                                contentDescription = meta.label
                                            )
                                        },
                                        label = { Text(meta.label, maxLines = 1) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                            selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                            indicatorColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            Crossfade(targetState = selectedTab, label = "tab_crossfade") { tab ->
                                when (tab) {
                                    AppTab.HOME -> HomeScreen(
                                        feedState = homeFeedState,
                                        selectedCategory = selectedCategory,
                                        onSelectCategory = viewModel::selectCategory,
                                        onRefresh = { viewModel.loadHomeFeed() },
                                        onOpenSearch = viewModel::openSearch,
                                        onOpenSettings = viewModel::openSettings,
                                        onOpenVideo = { viewModel.openVideo(it) },
                                        onOpenChannel = viewModel::openChannel,
                                        account = account,
                                        onOpenAccount = {
                                            if (account.isSignedIn) viewModel.openSettings()
                                            else viewModel.openAccountLogin()
                                        }
                                    )

                                    AppTab.SUBSCRIPTIONS -> SubscriptionsScreen(
                                        channels = subscriptions,
                                        feedState = subsFeedState,
                                        onRefresh = viewModel::refreshSubscriptionsFeed,
                                        onOpenChannel = { ch ->
                                            viewModel.openChannel(ch.channelId, ch.name, ch.avatarUrl)
                                        },
                                        onOpenVideo = { viewModel.openVideo(it) },
                                        onOpenSearch = viewModel::openSearch,
                                        account = account,
                                        onSignIn = viewModel::openAccountLogin
                                    )

                                    AppTab.DOWNLOADS -> DownloadsScreen(
                                        downloads = downloads,
                                        onPlayOffline = { dl ->
                                            viewModel.openVideo(
                                                VideoItem(
                                                    videoId = dl.videoId,
                                                    title = dl.title,
                                                    channelName = dl.channelName,
                                                    thumbnailUrl = dl.thumbnailUrl,
                                                    lastTranslatedLang = dl.language.uppercase()
                                                ),
                                                autoStartTranslate = false
                                            )
                                        },
                                        onDelete = viewModel::deleteDownload
                                    )

                                    AppTab.LIBRARY -> LibraryScreen(
                                        history = history,
                                        watchLater = watchLater,
                                        likedVideos = likedVideos,
                                        onOpenVideo = { viewModel.openVideo(it) },
                                        onOpenSettings = viewModel::openSettings,
                                        account = account,
                                        isSyncingAccount = isSyncingAccount,
                                        onSignIn = viewModel::openAccountLogin,
                                        onSyncAccount = viewModel::syncAccount,
                                        onSignOut = viewModel::signOutAccount
                                    )
                                }
                            }

                            when (val ov = overlayScreen) {
                                OverlayScreen.None -> Unit
                                OverlayScreen.Search -> SearchScreen(
                                    query = query,
                                    suggestions = suggestions,
                                    searchHistory = searchHistory,
                                    searchState = searchState,
                                    isOpeningUrl = isOpeningUrl,
                                    onQueryChange = viewModel::updateQueryInput,
                                    onSubmit = viewModel::submitInput,
                                    onRemoveHistoryItem = viewModel::removeSearchQuery,
                                    onClearHistory = viewModel::clearSearchHistory,
                                    onOpenVideo = { viewModel.openVideo(it) },
                                    onBack = viewModel::closeOverlay
                                )
                                OverlayScreen.Settings -> SettingsScreen(
                                    currentSettings = settings,
                                    historyCount = history.size,
                                    searchHistoryCount = searchHistory.size,
                                    onSave = viewModel::saveSettings,
                                    onClearHistory = viewModel::clearHistory,
                                    onClearSearchHistory = viewModel::clearSearchHistory,
                                    onBack = viewModel::closeOverlay,
                                    account = account,
                                    isSyncingAccount = isSyncingAccount,
                                    onSignInAccount = viewModel::openAccountLogin,
                                    onSyncAccount = viewModel::syncAccount,
                                    onSignOutAccount = viewModel::signOutAccount,
                                    onThemeModeChange = viewModel::setThemeMode,
                                    onEnhancementFlagsChange = viewModel::setEnhancementFlags
                                )
                                OverlayScreen.AccountLogin -> AccountLoginScreen(
                                    onLoginSuccess = viewModel::onAccountLoginSuccess,
                                    onBack = viewModel::closeOverlay
                                )
                                is OverlayScreen.Channel -> ChannelScreen(
                                    channelId = ov.channelId,
                                    name = ov.name,
                                    avatarUrl = ov.avatarUrl,
                                    isSubscribed = subscriptions.any { it.channelId == ov.channelId },
                                    feedState = channelFeedState,
                                    sortOrder = channelSortOrder,
                                    onSelectSortOrder = viewModel::setChannelSortOrder,
                                    onToggleSubscribe = {
                                        viewModel.toggleSubscribe(ov.channelId, ov.name, ov.avatarUrl)
                                    },
                                    onOpenVideo = { viewModel.openVideo(it) },
                                    onBack = viewModel::closeOverlay
                                )
                            }
                        }
                    }

                    val activeVideo = currentVideo
                    // Keep PlayerScreen mounted during fullscreen so orientation exit never recreates UI nodes
                    if (activeVideo != null && isExpanded) {
                        val activeChannelId = videoDetails?.channelId?.ifBlank { activeVideo.channelId }
                            ?: activeVideo.channelId
                        val activeChannelName = videoDetails?.channelName?.ifBlank { activeVideo.channelName }
                            ?: activeVideo.channelName
                        val activeChannelAvatar = videoDetails?.channelAvatarUrl?.ifBlank { activeVideo.channelAvatarUrl }
                            ?: activeVideo.channelAvatarUrl

                        PlayerScreen(
                            video = activeVideo,
                            videoDetails = videoDetails,
                            deArrowTitle = deArrowTitle,
                            rydVotes = rydVotes,
                            sponsorSegments = sponsorSegments,
                            comments = comments,
                            isLoadingComments = isLoadingComments,
                            isSubscribed = activeChannelId.isNotBlank() &&
                                subscriptions.any { it.channelId == activeChannelId },
                            isWatchLater = watchLater.any { it.videoId == activeVideo.videoId },
                            isLiked = likedVideos.any { it.videoId == activeVideo.videoId },
                            isDownloadingAudio = isDownloadingAudio,
                            votState = votState,
                            audioMix = audioMix,
                            effectiveOriginalVolume = effectiveOriginalVolume,
                            sourceLang = sourceLang,
                            targetLang = targetLang,
                            liveVoiceEnabled = liveVoice,
                            hasOAuthToken = settings.yandexOAuthToken.isNotBlank(),
                            isAudioBuffering = audioBuffering,
                            isAudioPlaying = audioPlaying,
                            audioError = audioError,
                            subtitleCues = subtitleCues,
                            currentPositionSeconds = currentPosition,
                            onMinimize = viewModel::minimizePlayer,
                            onDismiss = { viewModel.dismissPlayer() },
                            onOpenSettings = {
                                viewModel.minimizePlayer()
                                viewModel.openSettings()
                            },
                            onOpenChannel = viewModel::openChannel,
                            onOpenVideo = { viewModel.openVideo(it) },
                            onToggleSubscribe = {
                                viewModel.toggleSubscribe(activeChannelId, activeChannelName, activeChannelAvatar)
                            },
                            onToggleWatchLater = { viewModel.toggleWatchLater(activeVideo) },
                            onToggleLiked = { viewModel.toggleLiked(activeVideo) },
                            onDownloadAudio = viewModel::downloadCurrentVotAudio,
                            onLoadComments = viewModel::loadComments,
                            onSeek = viewModel::seekPlayer,
                            onStartTranslate = { bypass -> viewModel.startTranslation(bypass) },
                            onCancelTranslate = viewModel::cancelTranslation,
                            onVotEnabledChange = viewModel::setVotEnabled,
                            onSubtitlesEnabledChange = viewModel::setSubtitlesEnabled,
                            onOriginalVolumeChange = viewModel::setOriginalVolume,
                            onTranslationVolumeChange = viewModel::setTranslationVolume,
                            onSmartDuckingChange = viewModel::setSmartDucking,
                            onPlaybackSpeedChange = viewModel::setPlaybackSpeed,
                            onSourceLangChange = viewModel::setSourceLanguage,
                            onTargetLangChange = viewModel::setTargetLanguage,
                            onLiveVoiceChange = viewModel::setLiveVoice,
                            availableQualities = availableQualities,
                            selectedQuality = selectedQuality,
                            onSelectQuality = viewModel::selectVideoQuality,
                            onEnterFullscreen = { viewModel.setFullscreen(true) },
                            durationSeconds = currentDuration,
                            isVideoPlaying = isVideoPlaying,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            isFullscreen = isFullscreen,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(1f)
                        )
                    }
                }
            }
        }

        // Single persistent WebView mounted at root Box (outside Scaffold innerPadding)
        // so true immersive fullscreen fills 100% edge-to-edge without any status bar gap
        val activeVideo = currentVideo
        if (activeVideo != null) {
            // Do NOT resize the WebView when WebChromeClient.customView is active —
            // resizing + reparenting customView simultaneously deadlocks Chromium video on exit!
            val webViewModifier = when {
                isFullscreen && !isCustomFullscreen -> Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .zIndex(10f)
                isExpanded -> Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topInsetPadding + 48.dp)
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .zIndex(5f)
                else -> Modifier
                    .align(Alignment.BottomStart)
                    .size(1.dp)
                    .alpha(0.01f)
                    .zIndex(-1f)
            }
            YouTubeWebPlayer(
                videoId = activeVideo.videoId,
                controller = playerController,
                volumeFraction = effectiveOriginalVolume,
                playbackSpeed = audioMix.playbackSpeed,
                isAppFullscreen = isFullscreen && !isCustomFullscreen,
                onFullscreenChange = { fs, isCustom -> viewModel.setFullscreen(fs, isCustom) },
                onQualitiesUpdated = viewModel::onQualitiesUpdated,
                onTimeUpdate = { cur, dur, playing, buffering ->
                    viewModel.onPlayerTimeUpdate(cur, dur, playing, buffering)
                },
                onPlayerReady = viewModel::onPlayerReady,
                onEmbedError = { code ->
                    viewModel.showToast("Ошибка плеера YouTube ($code)")
                },
                pendingSeekSeconds = pendingSeek,
                onSeekConsumed = viewModel::consumePendingSeek,
                pendingPlayToggle = pendingPlayToggle,
                onPlayToggleConsumed = viewModel::consumePendingPlayToggle,
                pendingQuality = pendingQuality,
                onQualityConsumed = viewModel::consumePendingQuality,
                subtitlesEnabled = audioMix.subtitlesEnabled,
                modifier = webViewModifier
            )

            // Morphe YouTube / YaVoT floating translate icon right next to the bottom-right fullscreen button
            if (isExpanded && !isFullscreen) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topInsetPadding + 48.dp)
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .zIndex(15f)
                ) {
                    VotOverlayButton(
                        votState = votState,
                        votEnabled = audioMix.votEnabled,
                        onClick = onVotShortClick,
                        onLongClick = { showVotSheet = true },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 50.dp, bottom = 2.dp)
                    )
                }
            }

            // App-driven fullscreen controls overlay (auto-hides after 3.5s, tap anywhere on bottom/top bar to reveal)
            if (isFullscreen && !isCustomFullscreen) {
                var showControls by remember { mutableStateOf(true) }
                var fsDragging by remember { mutableStateOf(false) }
                var fsDragFraction by remember { mutableFloatStateOf(0f) }
                val safeDur = currentDuration.coerceAtLeast(1.0)
                val fsSlider = if (fsDragging) fsDragFraction else (currentPosition / safeDur).toFloat().coerceIn(0f, 1f)

                LaunchedEffect(showControls, fsDragging, isFullscreen) {
                    if (showControls && !fsDragging) {
                        kotlinx.coroutines.delay(3500)
                        showControls = false
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(20f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { showControls = !showControls }
                ) {
                    AnimatedVisibility(
                        visible = showControls,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                    ) {
                        IconButton(
                            onClick = {
                                playerController.exitFullscreen()
                                viewModel.setFullscreen(false)
                            },
                            modifier = Modifier
                                .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                .testTag("player_exit_fullscreen_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FullscreenExit,
                                contentDescription = "Выйти из полноэкранного режима",
                                tint = Color.White
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showControls,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Slider(
                                value = fsSlider,
                                onValueChange = {
                                    fsDragging = true
                                    fsDragFraction = it
                                },
                                onValueChangeFinished = {
                                    val target = (fsDragFraction * safeDur).coerceIn(0.0, safeDur)
                                    fsDragging = false
                                    viewModel.seekPlayer(target)
                                },
                                enabled = currentDuration > 1.0,
                                colors = SliderDefaults.colors(
                                    thumbColor = com.example.ui.theme.NewTubeRed,
                                    activeTrackColor = com.example.ui.theme.NewTubeRed,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.35f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${formatDuration(if (fsDragging) fsSlider * safeDur else currentPosition)} / ${formatDuration(currentDuration)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { viewModel.seekPlayer((currentPosition - 10.0).coerceAtLeast(0.0)) }) {
                                    Icon(Icons.Rounded.Replay10, contentDescription = "-10с", tint = Color.White)
                                }
                                IconButton(onClick = viewModel::togglePlayPause) {
                                    Icon(
                                        imageVector = if (isVideoPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isVideoPlaying) "Пауза" else "Играть",
                                        tint = Color.White
                                    )
                                }
                                IconButton(onClick = { viewModel.seekPlayer((currentPosition + 10.0).coerceAtMost(safeDur)) }) {
                                    Icon(Icons.Rounded.Forward10, contentDescription = "+10с", tint = Color.White)
                                }
                                VotOverlayButton(
                                    votState = votState,
                                    votEnabled = audioMix.votEnabled,
                                    onClick = onVotShortClick,
                                    onLongClick = { showVotSheet = true }
                                )
                                IconButton(
                                    onClick = {
                                        playerController.exitFullscreen()
                                        viewModel.setFullscreen(false)
                                    }
                                ) {
                                    Icon(Icons.Rounded.FullscreenExit, contentDescription = "Выйти", tint = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            if (showVotSheet) {
                VotControlBottomSheet(
                    votState = votState,
                    votEnabled = audioMix.votEnabled,
                    translationVolume = audioMix.translationVolume,
                    originalVolume = effectiveOriginalVolume,
                    liveVoiceEnabled = liveVoice,
                    hasOAuthToken = settings.yandexOAuthToken.isNotBlank(),
                    audioProxyEnabled = settings.audioProxyEnabled,
                    onDismiss = { showVotSheet = false },
                    onTranslationVolumeChange = viewModel::setTranslationVolume,
                    onOriginalVolumeChange = viewModel::setOriginalVolume,
                    onVolumeCommit = viewModel::persistMixVolumes,
                    onLiveVoiceChange = viewModel::setLiveVoice,
                    onAudioProxyChange = viewModel::setAudioProxyEnabled,
                    onToggleTranslation = onVotShortClick,
                    onRefreshTranslation = { viewModel.startTranslation(true) },
                    onOpenSettings = {
                        if (isFullscreen) {
                            playerController.exitFullscreen()
                            viewModel.setFullscreen(false)
                        }
                        viewModel.minimizePlayer()
                        viewModel.openSettings()
                    }
                )
            }
        }
    }
}
