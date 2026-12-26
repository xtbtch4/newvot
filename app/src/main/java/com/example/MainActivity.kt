package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ActiveScreen
import com.example.data.model.AppTab
import com.example.ui.MainViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.NewTubeVotTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.VotCyan
import com.example.ui.theme.VotCyanContainer

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShareIntent(intent)

        setContent {
            NewTubeVotTheme {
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

@Composable
private fun NewTubeVotApp(viewModel: MainViewModel) {
    val activeScreen by viewModel.activeScreen.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val query by viewModel.queryInput.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val isOpeningUrl by viewModel.isOpeningUrl.collectAsStateWithLifecycle()
    val votState by viewModel.votState.collectAsStateWithLifecycle()
    val audioMix by viewModel.audioMix.collectAsStateWithLifecycle()
    val effectiveOriginalVolume by viewModel.effectiveOriginalVolume.collectAsStateWithLifecycle()
    val sourceLang by viewModel.sourceLang.collectAsStateWithLifecycle()
    val targetLang by viewModel.targetLang.collectAsStateWithLifecycle()
    val liveVoice by viewModel.liveVoiceEnabled.collectAsStateWithLifecycle()
    val subtitleCues by viewModel.subtitleCues.collectAsStateWithLifecycle()
    val currentPosition by viewModel.currentVideoPosition.collectAsStateWithLifecycle()
    val currentDuration by viewModel.currentVideoDuration.collectAsStateWithLifecycle()
    val embedErrorCode by viewModel.embedErrorCode.collectAsStateWithLifecycle()
    val audioBuffering by viewModel.audioEngine.isBuffering.collectAsStateWithLifecycle()
    val audioPlaying by viewModel.audioEngine.isPlaying.collectAsStateWithLifecycle()
    val audioError by viewModel.audioEngine.error.collectAsStateWithLifecycle()

    val isPlayerOpen = activeScreen is ActiveScreen.Player

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp && !isPlayerOpen

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!isPlayerOpen && !useRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        tonalElevation = 0.dp
                    ) {
                        NavigationBarItem(
                            selected = selectedTab == AppTab.HOME,
                            onClick = { viewModel.selectTab(AppTab.HOME) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == AppTab.HOME) Icons.Rounded.Home else Icons.Outlined.Home,
                                    contentDescription = stringResource(R.string.nav_home)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_home)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = VotCyan,
                                selectedTextColor = VotCyan,
                                indicatorColor = VotCyanContainer
                            ),
                            modifier = Modifier.testTag("nav_home_item")
                        )
                        NavigationBarItem(
                            selected = selectedTab == AppTab.SETTINGS,
                            onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == AppTab.SETTINGS) Icons.Rounded.Settings else Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.nav_settings)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_settings)) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = VotCyan,
                                selectedTextColor = VotCyan,
                                indicatorColor = VotCyanContainer
                            ),
                            modifier = Modifier.testTag("nav_settings_item")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = ObsidianSurface) {
                        NavigationRailItem(
                            selected = selectedTab == AppTab.HOME,
                            onClick = { viewModel.selectTab(AppTab.HOME) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == AppTab.HOME) Icons.Rounded.Home else Icons.Outlined.Home,
                                    contentDescription = stringResource(R.string.nav_home)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_home)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = VotCyan,
                                selectedTextColor = VotCyan,
                                indicatorColor = VotCyanContainer
                            )
                        )
                        NavigationRailItem(
                            selected = selectedTab == AppTab.SETTINGS,
                            onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == AppTab.SETTINGS) Icons.Rounded.Settings else Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.nav_settings)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_settings)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = VotCyan,
                                selectedTextColor = VotCyan,
                                indicatorColor = VotCyanContainer
                            )
                        )
                    }
                }

                Crossfade(
                    targetState = activeScreen,
                    label = "screen_crossfade",
                    modifier = Modifier.weight(1f)
                ) { screen ->
                    when (screen) {
                        ActiveScreen.Main -> {
                            Crossfade(targetState = selectedTab, label = "tab_crossfade") { tab ->
                                when (tab) {
                                    AppTab.HOME -> HomeScreen(
                                        query = query,
                                        isOpeningUrl = isOpeningUrl,
                                        searchState = searchState,
                                        history = history,
                                        onQueryChange = viewModel::updateQueryInput,
                                        onSubmit = viewModel::submitInput,
                                        onOpenVideo = { viewModel.openVideo(it) },
                                        onOpenSettings = { viewModel.selectTab(AppTab.SETTINGS) }
                                    )

                                    AppTab.SETTINGS -> SettingsScreen(
                                        currentSettings = settings,
                                        historyCount = history.size,
                                        onSave = viewModel::saveSettings,
                                        onClearHistory = viewModel::clearHistory
                                    )
                                }
                            }
                        }

                        is ActiveScreen.Player -> {
                            PlayerScreen(
                                video = screen.video,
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
                                durationSeconds = currentDuration,
                                embedErrorCode = embedErrorCode,
                                onBack = { viewModel.closePlayer() },
                                onOpenSettings = { viewModel.closePlayer(navigateToSettings = true) },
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
                                onPlayerReady = viewModel::onPlayerReady,
                                onPlayerTimeUpdate = viewModel::onPlayerTimeUpdate,
                                onEmbedError = viewModel::onEmbedError
                            )
                        }
                    }
                }
            }
        }
    }
}
