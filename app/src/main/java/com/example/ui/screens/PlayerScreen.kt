package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Comment
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AudioMixSettings
import com.example.data.model.RydVotes
import com.example.data.model.SponsorSegment
import com.example.data.model.SubtitleCue
import com.example.data.model.VideoChapter
import com.example.data.model.VideoComment
import com.example.data.model.VideoDetails
import com.example.data.model.VideoItem
import com.example.data.model.VotLanguage
import com.example.data.model.VotState
import com.example.ui.components.ChannelAvatar
import com.example.ui.components.VideoCard
import com.example.ui.components.VotWaveformIndicator
import com.example.ui.components.formatCount
import com.example.ui.components.formatDuration
import com.example.ui.theme.SponsorGreen
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun PlayerScreen(
    video: VideoItem,
    videoDetails: VideoDetails?,
    deArrowTitle: String?,
    rydVotes: RydVotes?,
    sponsorSegments: List<SponsorSegment>,
    comments: List<VideoComment>,
    isLoadingComments: Boolean,
    isSubscribed: Boolean,
    isWatchLater: Boolean,
    isLiked: Boolean,
    isDownloadingAudio: Boolean,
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
    onMinimize: () -> Unit,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChannel: (channelId: String, name: String, avatarUrl: String) -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    onToggleSubscribe: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onToggleLiked: () -> Unit,
    onDownloadAudio: () -> Unit,
    onLoadComments: () -> Unit,
    onSeek: (Double) -> Unit,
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
    availableQualities: List<String> = emptyList(),
    selectedQuality: String = "auto",
    onSelectQuality: (String) -> Unit = {},
    onEnterFullscreen: () -> Unit = {},
    durationSeconds: Double = 0.0,
    isVideoPlaying: Boolean = false,
    onTogglePlayPause: () -> Unit = {},
    isFullscreen: Boolean = false,
    modifier: Modifier = Modifier
) {
    // Only minimize on Back when NOT in fullscreen — let MainActivity exit fullscreen first!
    BackHandler(enabled = !isFullscreen) { onMinimize() }

    val context = LocalContext.current
    var mixerExpanded by remember { mutableStateOf(false) }
    var descriptionExpanded by remember { mutableStateOf(false) }
    var commentsExpanded by remember { mutableStateOf(false) }
    var useOriginalTitle by remember(video.videoId) { mutableStateOf(false) }
    var qualityMenuExpanded by remember { mutableStateOf(false) }

    val qualityOptions = remember(availableQualities) {
        if (availableQualities.isNotEmpty()) {
            (listOf("auto") + availableQualities.filter { it != "auto" }).distinct()
        } else {
            listOf("auto", "hd1080", "hd720", "large", "medium", "small", "tiny")
        }
    }

    val displayTitle = when {
        !useOriginalTitle && !deArrowTitle.isNullOrBlank() -> deArrowTitle
        !videoDetails?.title.isNullOrBlank() -> videoDetails!!.title
        else -> video.title
    }
    val channelId = videoDetails?.channelId?.ifBlank { video.channelId } ?: video.channelId
    val channelName = videoDetails?.channelName?.ifBlank { video.channelName } ?: video.channelName
    val channelAvatar = videoDetails?.channelAvatarUrl?.ifBlank { video.channelAvatarUrl } ?: video.channelAvatarUrl

    val activeCue = remember(subtitleCues, currentPositionSeconds, audioMix.subtitlesEnabled) {
        if (!audioMix.subtitlesEnabled || subtitleCues.isEmpty()) null
        else subtitleCues.firstOrNull { currentPositionSeconds in it.startSeconds..it.endSeconds }
    }

    val shareVideo: () -> Unit = {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, video.watchUrl)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.player_share)))
    }

    val openInBrowser: () -> Unit = {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(video.watchUrl))
        context.startActivity(intent)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Fixed 48.dp top bar so the persistent WebView in MainActivity aligns precisely below it
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(Color.Black)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onMinimize,
                modifier = Modifier.testTag("player_minimize_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Свернуть плеер",
                    tint = Color.White
                )
            }
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            // Video Quality selector dropdown in player top bar
            Box {
                IconButton(
                    onClick = { qualityMenuExpanded = true },
                    modifier = Modifier.testTag("player_quality_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HighQuality,
                        contentDescription = "Качество видео",
                        tint = if (selectedQuality != "auto") MaterialTheme.colorScheme.secondary else Color.White
                    )
                }
                DropdownMenu(
                    expanded = qualityMenuExpanded,
                    onDismissRequest = { qualityMenuExpanded = false }
                ) {
                    qualityOptions.forEach { code ->
                        val isSelected = code == selectedQuality
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = formatQualityLabel(code) + if (isSelected) "  ✓" else "",
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                qualityMenuExpanded = false
                                onSelectQuality(code)
                            }
                        )
                    }
                }
            }
            IconButton(
                onClick = onEnterFullscreen,
                modifier = Modifier.testTag("player_fullscreen_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Fullscreen,
                    contentDescription = "На весь экран",
                    tint = Color.White
                )
            }
            IconButton(onClick = shareVideo) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = stringResource(R.string.player_share),
                    tint = Color.White
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("player_close_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Закрыть",
                    tint = Color.White
                )
            }
        }

        // Transparent 16:9 viewport reserved for the persistent WebView rendered by MainActivity
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Transparent)
        )

        // Native NewTube Seek Bar (with SponsorBlock segment ticks) & Transport Controls
        NativeSeekTransportBar(
            currentSeconds = currentPositionSeconds,
            durationSeconds = durationSeconds.takeIf { it > 0.5 } ?: video.durationSeconds,
            isPlaying = isVideoPlaying,
            sponsorSegments = sponsorSegments,
            onSeek = onSeek,
            onTogglePlay = onTogglePlayPause
        )

        // Synced VOT subtitle banner right under the transport bar
        AnimatedVisibility(visible = activeCue != null) {
            activeCue?.let { cue ->
                Surface(
                    color = Color.Black.copy(alpha = 0.9f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = cue.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Scrollable NewTube Watch details area
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 28.dp)
        ) {
            // Title, metadata & community enhancement badges
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { descriptionExpanded = !descriptionExpanded }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val metaLine = listOfNotNull(
                            videoDetails?.viewCountText?.ifBlank { null } ?: video.viewsText.ifBlank { null },
                            videoDetails?.publishDateText?.ifBlank { null } ?: video.publishedText.ifBlank { null }
                        ).joinToString(" • ")
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        if (sponsorSegments.isNotEmpty()) {
                            Surface(
                                color = SponsorGreen.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = SponsorGreen,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "SponsorBlock: ${sponsorSegments.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SponsorGreen
                                    )
                                }
                            }
                        }
                    }
                    if (!deArrowTitle.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clickable { useOriginalTitle = !useOriginalTitle }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (useOriginalTitle) "Показано исходное название (нажмите для DeArrow)"
                                else "Очищено DeArrow (нажмите для оригинала)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }

            // Channel Row with Subscribe button
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = channelId.isNotBlank()) {
                                onOpenChannel(channelId, channelName, channelAvatar)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ChannelAvatar(name = channelName, avatarUrl = channelAvatar, size = 38.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = channelName.ifBlank { "YouTube" },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subText = videoDetails?.subscriberCountText.orEmpty()
                            if (subText.isNotBlank()) {
                                Text(
                                    text = subText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    if (channelId.isNotBlank()) {
                        Button(
                            onClick = onToggleSubscribe,
                            shape = RoundedCornerShape(20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSubscribed) MaterialTheme.colorScheme.surfaceContainerHigh
                                else MaterialTheme.colorScheme.onBackground,
                                contentColor = if (isSubscribed) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.background
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("player_subscribe_button")
                        ) {
                            Text(
                                text = if (isSubscribed) "Вы подписаны" else "Подписаться",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }

            // Horizontal Action Pills Row (Like/Dislike RYD, VOT quick button, Download MP3, Watch Later, Share, Browser)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Like / Dislike pill with RYD counts
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .clickable(onClick = onToggleLiked)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("player_like_button"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                                    contentDescription = "Нравится",
                                    tint = if (isLiked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                                val likeLabel = when {
                                    rydVotes != null && rydVotes.likes > 0 -> formatCount(rydVotes.likes)
                                    !videoDetails?.likeCountText.isNullOrBlank() -> videoDetails!!.likeCountText
                                    else -> "Лайк"
                                }
                                Text(
                                    text = likeLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(22.dp)
                                    .background(MaterialTheme.colorScheme.outline)
                            )
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ThumbDown,
                                    contentDescription = "Не нравится",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                                if (rydVotes != null && rydVotes.dislikes > 0) {
                                    Text(
                                        text = formatCount(rydVotes.dislikes),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // Quick VOT pill
                    val isVotReady = votState is VotState.Ready
                    val isVotBusy = votState is VotState.CreatingSession ||
                        votState is VotState.Requesting ||
                        votState is VotState.Waiting
                    ActionPill(
                        icon = Icons.Rounded.Translate,
                        label = when {
                            isVotReady && audioMix.votEnabled -> "VOT вкл."
                            isVotReady -> "VOT выкл."
                            isVotBusy -> "VOT…"
                            else -> "VOT Перевод"
                        },
                        highlighted = isVotReady && audioMix.votEnabled,
                        onClick = {
                            when {
                                isVotReady -> onVotEnabledChange(!audioMix.votEnabled)
                                isVotBusy -> onCancelTranslate()
                                else -> onStartTranslate(false)
                            }
                        },
                        testTag = "player_vot_pill"
                    )

                    // Download VOT MP3 pill
                    if (isVotReady) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable(enabled = !isDownloadingAudio, onClick = onDownloadAudio)
                                .testTag("player_download_vot_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isDownloadingAudio) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = "Скачать VOT",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = if (isDownloadingAudio) "Сохранение…" else "Скачать VOT",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    ActionPill(
                        icon = if (isWatchLater) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        label = if (isWatchLater) "Сохранено" else "Смотреть позже",
                        highlighted = isWatchLater,
                        onClick = onToggleWatchLater,
                        testTag = "player_watch_later_button"
                    )
                    ActionPill(
                        icon = Icons.Rounded.Share,
                        label = stringResource(R.string.player_share),
                        onClick = shareVideo
                    )
                    ActionPill(
                        icon = Icons.Rounded.OpenInBrowser,
                        label = stringResource(R.string.player_open_browser),
                        onClick = openInBrowser
                    )
                }
            }

            // VOT Status HUD Card
            item {
                VotStatusHudCard(
                    votState = votState,
                    audioMix = audioMix,
                    isAudioBuffering = isAudioBuffering,
                    isAudioPlaying = isAudioPlaying,
                    audioError = audioError,
                    onStartTranslate = { onStartTranslate(false) },
                    onRefreshTranslate = { onStartTranslate(true) },
                    onCancelTranslate = onCancelTranslate,
                    onVotEnabledChange = onVotEnabledChange,
                    onOpenSettings = onOpenSettings,
                    onToggleMixer = { mixerExpanded = !mixerExpanded },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )
            }

            // Expandable Audio Mixer & Language Controls
            item {
                AudioMixerCard(
                    expanded = mixerExpanded,
                    onToggleExpanded = { mixerExpanded = !mixerExpanded },
                    audioMix = audioMix,
                    effectiveOriginalVolume = effectiveOriginalVolume,
                    sourceLang = sourceLang,
                    targetLang = targetLang,
                    liveVoiceEnabled = liveVoiceEnabled,
                    hasOAuthToken = hasOAuthToken,
                    hasSubtitles = subtitleCues.isNotEmpty(),
                    onSourceLangChange = onSourceLangChange,
                    onTargetLangChange = onTargetLangChange,
                    onOriginalVolumeChange = onOriginalVolumeChange,
                    onTranslationVolumeChange = onTranslationVolumeChange,
                    onSmartDuckingChange = onSmartDuckingChange,
                    onSubtitlesEnabledChange = onSubtitlesEnabledChange,
                    onLiveVoiceChange = onLiveVoiceChange,
                    onPlaybackSpeedChange = onPlaybackSpeedChange,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            // Expandable Description & Tappable Chapters
            val description = videoDetails?.description.orEmpty()
            val chapters = videoDetails?.chapters.orEmpty()
            if (description.isNotBlank() || chapters.isNotEmpty()) {
                item {
                    DescriptionAndChaptersCard(
                        description = description,
                        chapters = chapters,
                        expanded = descriptionExpanded,
                        onToggleExpanded = { descriptionExpanded = !descriptionExpanded },
                        onSeekChapter = onSeek,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Comments Panel (lazy loaded on expand)
            if (videoDetails?.commentsContinuation != null || comments.isNotEmpty()) {
                item {
                    CommentsCard(
                        comments = comments,
                        isLoading = isLoadingComments,
                        expanded = commentsExpanded,
                        onToggleExpanded = {
                            val next = !commentsExpanded
                            commentsExpanded = next
                            if (next) onLoadComments()
                        },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            // Related Videos
            val related = videoDetails?.relatedVideos.orEmpty()
            if (related.isNotEmpty()) {
                item {
                    Text(
                        text = "Похожие видео",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 6.dp)
                    )
                }
                items(related, key = { "rel_${it.videoId}" }) { item ->
                    VideoCard(item = item, onClick = { onOpenVideo(item) })
                }
            }
        }
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    testTag: String? = null
) {
    Surface(
        color = if (highlighted) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(24.dp),
        border = if (highlighted) BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)) else null,
        modifier = Modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (highlighted) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun VotStatusHudCard(
    votState: VotState,
    audioMix: AudioMixSettings,
    isAudioBuffering: Boolean,
    isAudioPlaying: Boolean,
    audioError: String?,
    onStartTranslate: () -> Unit,
    onRefreshTranslate: () -> Unit,
    onCancelTranslate: () -> Unit,
    onVotEnabledChange: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onToggleMixer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.secondary
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                votState is VotState.Ready && audioMix.votEnabled -> accent.copy(alpha = 0.6f)
                votState is VotState.Error || audioError != null -> StatusError.copy(alpha = 0.6f)
                else -> MaterialTheme.colorScheme.outline
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (votState) {
                VotState.Idle -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Yandex VOT v3",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Закадровый перевод с авто-приглушением",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = onStartTranslate,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vot_translate_button")
                        ) {
                            Text("Перевести")
                        }
                    }
                }

                VotState.CreatingSession, VotState.Requesting -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = accent
                        )
                        Text(
                            text = stringResource(
                                if (votState is VotState.CreatingSession) R.string.player_vot_session
                                else R.string.player_vot_requesting
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onCancelTranslate) {
                            Text(stringResource(R.string.player_vot_cancel))
                        }
                    }
                }

                is VotState.Waiting -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = StatusWarning
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (votState.remainingSeconds != null) {
                                    stringResource(R.string.player_vot_waiting_eta, votState.remainingSeconds)
                                } else {
                                    votState.message.ifBlank { stringResource(R.string.player_vot_waiting) }
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Попытка #${votState.attempt} — ожидайте готовности аудио",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = onCancelTranslate) {
                            Text(stringResource(R.string.player_vot_cancel))
                        }
                    }
                }

                is VotState.Ready -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VotWaveformIndicator(
                            isActive = audioMix.votEnabled && isAudioPlaying && !isAudioBuffering,
                            color = if (audioMix.votEnabled) accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = buildString {
                                    append(votState.sourceLanguage.uppercase())
                                    append(" → ")
                                    append(votState.targetLanguage.uppercase())
                                    if (votState.isLivelyVoice) append(" • Live Voice")
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (audioMix.votEnabled) accent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = when {
                                    audioError != null -> audioError
                                    isAudioBuffering -> "Буферизация озвучки…"
                                    audioMix.votEnabled -> stringResource(R.string.player_vot_active)
                                    else -> stringResource(R.string.player_vot_paused)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (audioError != null) StatusError
                                else if (audioMix.votEnabled) StatusSuccess
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onRefreshTranslate,
                            modifier = Modifier.testTag("vot_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.player_vot_refresh),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = audioMix.votEnabled,
                            onCheckedChange = onVotEnabledChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                                checkedTrackColor = accent
                            ),
                            modifier = Modifier.testTag("vot_active_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Оригинал: ${(audioMix.originalVolume * 100).toInt()}% • VOT: ${(audioMix.translationVolume * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onToggleMixer) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Микшер")
                        }
                    }
                }

                is VotState.Error -> {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = StatusError,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = votState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = StatusError
                            )
                            if (!votState.code.isNullOrBlank()) {
                                Text(
                                    text = "Код: ${votState.code}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (votState.canRetry) {
                            Button(
                                onClick = onStartTranslate,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text(stringResource(R.string.player_vot_retry))
                            }
                        }
                        OutlinedButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Настройки VOT")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioMixerCard(
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    audioMix: AudioMixSettings,
    effectiveOriginalVolume: Float,
    sourceLang: String,
    targetLang: String,
    liveVoiceEnabled: Boolean,
    hasOAuthToken: Boolean,
    hasSubtitles: Boolean,
    onSourceLangChange: (String) -> Unit,
    onTargetLangChange: (String) -> Unit,
    onOriginalVolumeChange: (Float) -> Unit,
    onTranslationVolumeChange: (Float) -> Unit,
    onSmartDuckingChange: (Boolean) -> Unit,
    onSubtitlesEnabledChange: (Boolean) -> Unit,
    onLiveVoiceChange: (Boolean) -> Unit,
    onPlaybackSpeedChange: (Float) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.secondary
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("mixer_toggle_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.player_mixer_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    // Source / Target language dropdowns
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LanguageSelector(
                            label = stringResource(R.string.player_source_lang),
                            selectedCode = sourceLang,
                            options = VotLanguage.sourceOptions,
                            onSelect = onSourceLangChange,
                            modifier = Modifier.weight(1f)
                        )
                        LanguageSelector(
                            label = stringResource(R.string.player_target_lang),
                            selectedCode = targetLang,
                            options = VotLanguage.targetOptions,
                            onSelect = onTargetLangChange,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // VOT volume slider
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
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                                Text(
                                    text = stringResource(R.string.player_translation_volume),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "${(audioMix.translationVolume * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = accent
                            )
                        }
                        Slider(
                            value = audioMix.translationVolume,
                            onValueChange = onTranslationVolumeChange,
                            colors = SliderDefaults.colors(
                                thumbColor = accent,
                                activeTrackColor = accent
                            ),
                            modifier = Modifier.testTag("vot_volume_slider")
                        )
                    }

                    // Original volume slider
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
                                    Icons.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.player_original_volume),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            val pct = (audioMix.originalVolume * 100).toInt()
                            val effPct = (effectiveOriginalVolume * 100).toInt()
                            Text(
                                text = if (effPct != pct) "$pct% (акт. $effPct%)" else "$pct%",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Slider(
                            value = audioMix.originalVolume,
                            onValueChange = onOriginalVolumeChange,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.onSurface,
                                activeTrackColor = MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.testTag("original_volume_slider")
                        )
                    }

                    // Smart Ducking toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = stringResource(R.string.player_ducking_title),
                                style = MaterialTheme.typography.bodyMedium,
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
                                checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                                checkedTrackColor = accent
                            )
                        )
                    }

                    // Subtitles toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Subtitles, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (hasSubtitles) stringResource(R.string.player_subtitles_title)
                                else "${stringResource(R.string.player_subtitles_title)} (нет дорожки)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Switch(
                            checked = audioMix.subtitlesEnabled,
                            onCheckedChange = onSubtitlesEnabledChange
                        )
                    }

                    // Live Voice toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.player_live_voice),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (!hasOAuthToken) {
                                Text(
                                    text = stringResource(R.string.player_live_voice_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.clickable(onClick = onOpenSettings)
                                )
                            }
                        }
                        Switch(
                            checked = liveVoiceEnabled,
                            onCheckedChange = onLiveVoiceChange
                        )
                    }

                    // Playback speed chips
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.player_speed_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { speed ->
                                val selected = kotlin.math.abs(audioMix.playbackSpeed - speed) < 0.01f
                                FilterChip(
                                    selected = selected,
                                    onClick = { onPlaybackSpeedChange(speed) },
                                    label = {
                                        Text(
                                            if (speed % 1f == 0f) "${speed.toInt()}x"
                                            else "${speed}x"
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = accent
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageSelector(
    label: String,
    selectedCode: String,
    options: List<VotLanguage>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = VotLanguage.fromCode(selectedCode)

    Box(modifier = modifier) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clickable { expanded = true }
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = selected.labelRu,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { lang ->
                DropdownMenuItem(
                    text = { Text("${lang.labelRu} (${lang.shortCode})") },
                    onClick = {
                        expanded = false
                        onSelect(lang.code)
                    }
                )
            }
        }
    }
}

@Composable
private fun DescriptionAndChaptersCard(
    description: String,
    chapters: List<VideoChapter>,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSeekChapter: (Double) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpanded)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (chapters.isNotEmpty()) "Описание и главы (${chapters.size})" else "Описание",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (chapters.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    chapters.take(15).forEach { chapter ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.clickable { onSeekChapter(chapter.startSeconds) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = formatDuration(chapter.startSeconds),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                                Text(
                                    text = chapter.title,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (description.isNotBlank()) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CommentsCard(
    comments: List<VideoComment>,
    isLoading: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Comment,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (comments.isNotEmpty()) "Комментарии (${comments.size})" else "Комментарии",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (isLoading) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    } else if (comments.isEmpty()) {
                        Text(
                            text = "Комментарии отсутствуют или отключены автором.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        comments.take(25).forEach { comment ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                ChannelAvatar(
                                    name = comment.author,
                                    avatarUrl = comment.authorAvatarUrl,
                                    size = 30.dp
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = comment.author,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (comment.isCreator) MaterialTheme.colorScheme.secondary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (comment.publishedText.isNotBlank()) {
                                            Text(
                                                text = comment.publishedText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = comment.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (comment.likeCountText.isNotBlank()) {
                                        Text(
                                            text = "👍 ${comment.likeCountText}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatQualityLabel(code: String): String = when (code) {
    "auto" -> "Авто"
    "highres" -> "4K / Макс."
    "hd2160" -> "2160p (4K)"
    "hd1440" -> "1440p (2K)"
    "hd1080" -> "1080p HD"
    "hd720" -> "720p HD"
    "large" -> "480p"
    "medium" -> "360p"
    "small" -> "240p"
    "tiny" -> "144p"
    else -> code
}

@Composable
private fun NativeSeekTransportBar(
    currentSeconds: Double,
    durationSeconds: Double,
    isPlaying: Boolean,
    sponsorSegments: List<SponsorSegment>,
    onSeek: (Double) -> Unit,
    onTogglePlay: () -> Unit
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val safeDuration = durationSeconds.coerceAtLeast(1.0)
    val sliderValue = if (isDragging) {
        dragFraction
    } else {
        (currentSeconds / safeDuration).toFloat().coerceIn(0f, 1f)
    }
    val displayedSec = if (isDragging) sliderValue * safeDuration else currentSeconds

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Slider(
                    value = sliderValue,
                    onValueChange = {
                        isDragging = true
                        dragFraction = it
                    },
                    onValueChangeFinished = {
                        val target = (dragFraction * safeDuration).coerceIn(0.0, safeDuration)
                        isDragging = false
                        onSeek(target)
                    },
                    enabled = durationSeconds > 1.0,
                    colors = SliderDefaults.colors(
                        thumbColor = com.example.ui.theme.NewTubeRed,
                        activeTrackColor = com.example.ui.theme.NewTubeRed,
                        inactiveTrackColor = MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .testTag("player_seek_slider")
                )
                // SponsorBlock segment markers along the seek track
                if (sponsorSegments.isNotEmpty() && durationSeconds > 1.0) {
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.Center)
                            .padding(horizontal = 10.dp)
                    ) {
                        sponsorSegments.forEach { seg ->
                            val startX = (seg.startSeconds / safeDuration).toFloat().coerceIn(0f, 1f) * size.width
                            val endX = (seg.endSeconds / safeDuration).toFloat().coerceIn(0f, 1f) * size.width
                            if (endX > startX) {
                                drawRect(
                                    color = SponsorGreen,
                                    topLeft = Offset(startX, 0f),
                                    size = Size((endX - startX).coerceAtLeast(3f), size.height)
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatDuration(displayedSec),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isDragging) com.example.ui.theme.NewTubeRed
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(56.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { onSeek((currentSeconds - 10.0).coerceAtLeast(0.0)) },
                        modifier = Modifier.testTag("player_rewind_10_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Назад на 10 секунд",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier.testTag("player_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Пауза" else "Воспроизвести",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = {
                            val target = (currentSeconds + 10.0).coerceAtMost(safeDuration)
                            onSeek(target)
                        },
                        modifier = Modifier.testTag("player_forward_10_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Вперёд на 10 секунд",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Text(
                    text = if (durationSeconds > 0.5) formatDuration(durationSeconds) else "--:--",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    modifier = Modifier.width(56.dp)
                )
            }
        }
    }
}


