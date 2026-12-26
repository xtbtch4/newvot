package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AudioMixSettings
import com.example.data.model.SubtitleCue
import com.example.data.model.VideoItem
import com.example.data.model.VotLanguage
import com.example.data.model.VotState
import com.example.ui.components.VotWaveformIndicator
import com.example.ui.components.formatDuration
import com.example.ui.player.YouTubePlayerController
import com.example.ui.player.YouTubeWebPlayer
import com.example.ui.theme.NewTubeCrimson
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardHigh
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.StatusError
import com.example.ui.theme.VotCyan
import com.example.ui.theme.VotCyanContainer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
    video: VideoItem,
    votState: VotState,
    audioMix: AudioMixSettings,
    effectiveOriginalVolume: Float,
    sourceLang: String,
    targetLang: String,
    liveVoiceEnabled: Boolean,
    hasOAuthToken: Boolean,
    isAudioBuffering: Boolean,
    isAudioPlaying: Boolean,
    audioError: String?,
    subtitleCues: List<SubtitleCue>,
    currentPositionSeconds: Double,
    durationSeconds: Double,
    embedErrorCode: Int?,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartTranslate: (bypassCache: Boolean) -> Unit,
    onCancelTranslate: () -> Unit,
    onVotEnabledChange: (Boolean) -> Unit,
    onSubtitlesEnabledChange: (Boolean) -> Unit,
    onOriginalVolumeChange: (Float) -> Unit,
    onTranslationVolumeChange: (Float) -> Unit,
    onSmartDuckingChange: (Boolean) -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onSourceLangChange: (String) -> Unit,
    onTargetLangChange: (String) -> Unit,
    onLiveVoiceChange: (Boolean) -> Unit,
    onPlayerReady: (Double) -> Unit,
    onPlayerTimeUpdate: (Double, Double, Boolean) -> Unit,
    onEmbedError: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val playerController = remember(video.videoId) { YouTubePlayerController() }
    var mixerExpanded by remember { mutableStateOf(true) }

    val activeCue = remember(subtitleCues, currentPositionSeconds) {
        subtitleCues.firstOrNull { currentPositionSeconds in it.startSeconds..it.endSeconds }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Compact Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("player_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.player_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "${video.title}\n${video.youtubeUrl}")
                    }
                    context.startActivity(Intent.createChooser(shareIntent, video.title))
                },
                modifier = Modifier.testTag("player_share_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.player_share),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(video.watchUrl)))
                },
                modifier = Modifier.testTag("player_open_browser_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInBrowser,
                    contentDescription = stringResource(R.string.player_open_browser),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 16:9 YouTube Player Surface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 820.dp)
                .align(Alignment.CenterHorizontally)
                .aspectRatio(16f / 9f)
                .background(Color.Black)
        ) {
            YouTubeWebPlayer(
                videoId = video.videoId,
                controller = playerController,
                volumeFraction = effectiveOriginalVolume,
                playbackSpeed = audioMix.playbackSpeed,
                onPlayerReady = onPlayerReady,
                onTimeUpdate = onPlayerTimeUpdate,
                onEmbedError = onEmbedError,
                modifier = Modifier.fillMaxSize()
            )

            if (embedErrorCode == 101 || embedErrorCode == 150) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.88f))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = NewTubeCrimson,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = stringResource(R.string.player_embed_error),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(video.watchUrl)))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NewTubeCrimson),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.player_open_browser))
                        }
                    }
                }
            }
        }

        // Scrollable VOT controls & video metadata
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .widthIn(max = 680.dp)
                .align(Alignment.CenterHorizontally)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live synced subtitle banner
            AnimatedVisibility(visible = audioMix.subtitlesEnabled && activeCue != null) {
                Surface(
                    color = Color.Black.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, VotCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = activeCue?.text.orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // Primary VOT Status HUD Card
            VotStatusCard(
                votState = votState,
                votEnabled = audioMix.votEnabled,
                isAudioBuffering = isAudioBuffering,
                isAudioPlaying = isAudioPlaying,
                audioError = audioError,
                sourceLang = sourceLang,
                targetLang = targetLang,
                onStartTranslate = { onStartTranslate(false) },
                onRefreshTranslate = { onStartTranslate(true) },
                onCancelTranslate = onCancelTranslate,
                onToggleVot = { onVotEnabledChange(!audioMix.votEnabled) },
                onOpenSettings = onOpenSettings
            )

            // Video Details
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = video.channelName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (durationSeconds > 1.0) {
                        Text(
                            text = "• ${formatDuration(currentPositionSeconds)} / ${formatDuration(durationSeconds)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = VotCyan
                        )
                    }
                }
            }

            // Audio Mixer & Language Settings Card
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(),
                color = ObsidianCard,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, ObsidianOutline)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = VotCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.player_mixer_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { mixerExpanded = !mixerExpanded },
                            modifier = Modifier.testTag("toggle_mixer_button")
                        ) {
                            Icon(
                                imageVector = if (mixerExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AnimatedVisibility(visible = mixerExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider(color = ObsidianOutline.copy(alpha = 0.6f))

                            // Language pair selectors
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LanguageDropdown(
                                    label = stringResource(R.string.player_source_lang),
                                    selectedCode = sourceLang,
                                    options = VotLanguage.sourceOptions,
                                    onSelect = onSourceLangChange,
                                    modifier = Modifier.weight(1f)
                                )
                                LanguageDropdown(
                                    label = stringResource(R.string.player_target_lang),
                                    selectedCode = targetLang,
                                    options = VotLanguage.targetOptions,
                                    onSelect = onTargetLangChange,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            // Volume Sliders
                            VolumeSliderRow(
                                label = stringResource(R.string.player_translation_volume),
                                value = audioMix.translationVolume,
                                accentColor = VotCyan,
                                onValueChange = onTranslationVolumeChange
                            )
                            VolumeSliderRow(
                                label = stringResource(R.string.player_original_volume),
                                value = audioMix.originalVolume,
                                accentColor = NewTubeCrimson,
                                onValueChange = onOriginalVolumeChange
                            )

                            // Smart Ducking toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = stringResource(R.string.player_ducking_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(R.string.player_ducking_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = audioMix.smartDucking,
                                    onCheckedChange = onSmartDuckingChange,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ObsidianBg,
                                        checkedTrackColor = VotCyan
                                    ),
                                    modifier = Modifier.testTag("smart_ducking_switch")
                                )
                            }

                            // Subtitles toggle (if available or general)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ClosedCaption,
                                        contentDescription = null,
                                        tint = VotCyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (subtitleCues.isNotEmpty()) {
                                            "${stringResource(R.string.player_subtitles_title)} (${subtitleCues.size})"
                                        } else {
                                            stringResource(R.string.player_subtitles_title)
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Switch(
                                    checked = audioMix.subtitlesEnabled,
                                    onCheckedChange = onSubtitlesEnabledChange,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = ObsidianBg,
                                        checkedTrackColor = VotCyan
                                    ),
                                    modifier = Modifier.testTag("subtitles_switch")
                                )
                            }

                            // Live Voice toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.GraphicEq,
                                            contentDescription = null,
                                            tint = NewTubeCrimson,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.player_live_voice),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (!hasOAuthToken) {
                                        Text(
                                            text = stringResource(R.string.player_live_voice_hint),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = liveVoiceEnabled,
                                    onCheckedChange = onLiveVoiceChange,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = NewTubeCrimson
                                    ),
                                    modifier = Modifier.testTag("live_voice_switch")
                                )
                            }

                            // Synced playback speed chips
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(R.string.player_speed_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                                        val selected = audioMix.playbackSpeed == speed
                                        val label = if (speed == 1.0f) "1x" else "${speed}x"
                                        FilterChip(
                                            selected = selected,
                                            onClick = { onPlaybackSpeedChange(speed) },
                                            label = { Text(label) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = VotCyanContainer,
                                                selectedLabelColor = VotCyan
                                            ),
                                            modifier = Modifier.testTag("speed_chip_$label")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun VotStatusCard(
    votState: VotState,
    votEnabled: Boolean,
    isAudioBuffering: Boolean,
    isAudioPlaying: Boolean,
    audioError: String?,
    sourceLang: String,
    targetLang: String,
    onStartTranslate: () -> Unit,
    onRefreshTranslate: () -> Unit,
    onCancelTranslate: () -> Unit,
    onToggleVot: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val srcLabel = VotLanguage.fromCode(sourceLang).shortCode
    val dstLabel = VotLanguage.fromCode(targetLang).shortCode

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = when (votState) {
            is VotState.Ready -> VotCyanContainer
            is VotState.Error -> ObsidianCardHigh
            else -> ObsidianCard
        },
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            width = 1.dp,
            color = when (votState) {
                is VotState.Ready -> VotCyan.copy(alpha = 0.65f)
                is VotState.Error -> StatusError.copy(alpha = 0.6f)
                is VotState.Waiting, VotState.Requesting, VotState.CreatingSession -> VotCyan.copy(alpha = 0.45f)
                VotState.Idle -> ObsidianOutline
            }
        )
    ) {
        when (votState) {
            VotState.Idle -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Yandex VOT • $srcLabel → $dstLabel",
                            style = MaterialTheme.typography.titleSmall,
                            color = VotCyan
                        )
                        Text(
                            text = "Закадровый нейросетевой перевод аудио",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onStartTranslate,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VotCyan,
                            contentColor = ObsidianBg
                        ),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("start_vot_button")
                    ) {
                        Icon(Icons.Rounded.Translate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Перевести")
                    }
                }
            }

            VotState.CreatingSession, VotState.Requesting, is VotState.Waiting -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 2.5.dp,
                        color = VotCyan
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        val title = when (votState) {
                            VotState.CreatingSession -> stringResource(R.string.player_vot_session)
                            VotState.Requesting -> stringResource(R.string.player_vot_requesting)
                            is VotState.Waiting -> {
                                if (votState.remainingSeconds != null) {
                                    stringResource(R.string.player_vot_waiting_eta, votState.remainingSeconds)
                                } else {
                                    stringResource(R.string.player_vot_waiting)
                                }
                            }
                            else -> ""
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        if (votState is VotState.Waiting && votState.message.isNotBlank()) {
                            Text(
                                text = votState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onCancelTranslate,
                        modifier = Modifier.testTag("cancel_vot_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.player_vot_cancel),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is VotState.Ready -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VotWaveformIndicator(
                            isActive = votEnabled && (isAudioPlaying || isAudioBuffering),
                            color = if (votEnabled) VotCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (votEnabled) {
                                    stringResource(R.string.player_vot_active)
                                } else {
                                    stringResource(R.string.player_vot_paused)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (votEnabled) VotCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${votState.sourceLanguage.uppercase()} → ${votState.targetLanguage.uppercase()}" +
                                    (if (votState.isLivelyVoice) " • Live Voice" else "") +
                                    (if (isAudioBuffering) " • Буферизация…" else ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onRefreshTranslate,
                            modifier = Modifier.testTag("refresh_vot_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.player_vot_refresh),
                                tint = VotCyan
                            )
                        }
                        Switch(
                            checked = votEnabled,
                            onCheckedChange = { onToggleVot() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianBg,
                                checkedTrackColor = VotCyan
                            ),
                            modifier = Modifier.testTag("toggle_vot_active_switch")
                        )
                    }
                    if (!audioError.isNullOrBlank()) {
                        Text(
                            text = audioError,
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusError
                        )
                    }
                }
            }

            is VotState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = StatusError,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = votState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onOpenSettings,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, ObsidianOutline),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vot_error_settings_button")
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Настройки VOT")
                        }
                        Button(
                            onClick = onStartTranslate,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = VotCyan,
                                contentColor = ObsidianBg
                            ),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("retry_vot_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.player_vot_retry))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VolumeSliderRow(
    label: String,
    value: Float,
    accentColor: Color,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "${(value * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = accentColor
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = ObsidianOutline
            )
        )
    }
}

@Composable
private fun LanguageDropdown(
    label: String,
    selectedCode: String,
    options: List<VotLanguage>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val current = VotLanguage.fromCode(selectedCode)

    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, ObsidianOutline),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = current.labelRu,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = VotCyan
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = ObsidianCardHigh
        ) {
            options.forEach { lang ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "${lang.labelRu} (${lang.shortCode})",
                            color = if (lang.code == current.code) VotCyan else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    onClick = {
                        onSelect(lang.code)
                        expanded = false
                    }
                )
            }
        }
    }
}
