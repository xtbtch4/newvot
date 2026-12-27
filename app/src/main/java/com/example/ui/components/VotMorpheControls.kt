package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.VotState
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.VotCyan
import kotlin.math.roundToInt

/**
 * Floating translate button styled after Morphe YouTube / YaVoT.
 * - Short tap toggles or starts/cancels Yandex VOT translation.
 * - Long press opens the VOT bottom sheet controls.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VotOverlayButton(
    votState: VotState,
    votEnabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val isLoading = votState is VotState.CreatingSession ||
        votState is VotState.Requesting ||
        votState is VotState.Waiting
    val isActive = votState is VotState.Ready && votEnabled
    val isPaused = votState is VotState.Ready && !votEnabled
    val isError = votState is VotState.Error

    val iconTint by animateColorAsState(
        targetValue = when {
            isActive -> VotCyan
            isError -> StatusError
            votState is VotState.Waiting -> StatusWarning
            isPaused -> Color.White.copy(alpha = 0.65f)
            else -> Color.White
        },
        label = "vot_overlay_tint"
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            isActive -> VotCyan.copy(alpha = 0.9f)
            votState is VotState.Waiting -> StatusWarning.copy(alpha = 0.85f)
            isError -> StatusError.copy(alpha = 0.85f)
            else -> Color.White.copy(alpha = 0.22f)
        },
        label = "vot_overlay_border"
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "Переключить перевод Яндекс",
                onLongClickLabel = "Открыть настройки перевода",
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
            .testTag("vot_overlay_button"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.56f))
                .border(width = if (isActive || isError) 1.5.dp else 0.75.dp, color = borderColor, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = if (votState is VotState.Waiting) StatusWarning else VotCyan
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Translate,
                    contentDescription = "Перевод озвучивания (Яндекс) — нажмите для включения, удерживайте для настроек",
                    tint = iconTint,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        if (isActive || votState is VotState.Waiting) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (isActive) VotCyan else StatusWarning)
                    .border(1.dp, Color.Black.copy(alpha = 0.7f), CircleShape)
            )
        }
    }
}

/**
 * Rounded modal bottom sheet matching the Morphe YouTube YaVoT control dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VotControlBottomSheet(
    votState: VotState,
    votEnabled: Boolean,
    translationVolume: Float,
    originalVolume: Float,
    liveVoiceEnabled: Boolean,
    hasOAuthToken: Boolean,
    audioProxyEnabled: Boolean,
    onDismiss: () -> Unit,
    onTranslationVolumeChange: (Float) -> Unit,
    onOriginalVolumeChange: (Float) -> Unit,
    onVolumeCommit: () -> Unit,
    onLiveVoiceChange: (Boolean) -> Unit,
    onAudioProxyChange: (Boolean) -> Unit,
    onToggleTranslation: () -> Unit,
    onRefreshTranslation: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            )
        },
        modifier = Modifier.testTag("vot_control_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Перевод озвучивания (Яндекс)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            val (statusText, statusColor) = when (votState) {
                is VotState.Idle -> "Перевод остановлен" to MaterialTheme.colorScheme.onSurfaceVariant
                is VotState.CreatingSession -> "Создание сессии Yandex VOT…" to VotCyan
                is VotState.Requesting -> "Запрос перевода…" to VotCyan
                is VotState.Waiting -> {
                    val eta = votState.remainingSeconds?.takeIf { it > 0 }?.let { " (~$it сек)" }.orEmpty()
                    (votState.message + eta) to StatusWarning
                }
                is VotState.Ready -> {
                    if (votEnabled) {
                        val pair = "${votState.sourceLanguage.uppercase()} → ${votState.targetLanguage.uppercase()}"
                        "Озвучка активна ($pair)" to MaterialTheme.colorScheme.primary
                    } else {
                        "Перевод на паузе" to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                }
                is VotState.Error -> votState.message to StatusError
            }

            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                color = statusColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            VotVolumeSliderBlock(
                labelPrefix = "Громкость перевода",
                value = translationVolume,
                sliderTestTag = "vot_sheet_translation_slider",
                minusTestTag = "vot_sheet_translation_minus",
                plusTestTag = "vot_sheet_translation_plus",
                onValueChange = onTranslationVolumeChange,
                onCommit = onVolumeCommit
            )

            Spacer(modifier = Modifier.height(18.dp))

            VotVolumeSliderBlock(
                labelPrefix = "Громкость оригинального аудио",
                value = originalVolume,
                sliderTestTag = "vot_sheet_original_slider",
                minusTestTag = "vot_sheet_original_minus",
                plusTestTag = "vot_sheet_original_plus",
                onValueChange = onOriginalVolumeChange,
                onCommit = onVolumeCommit
            )

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "Стиль озвучки",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                VoiceStylePillButton(
                    label = "Стандартный",
                    selected = !liveVoiceEnabled,
                    onClick = { onLiveVoiceChange(false) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vot_sheet_voice_standard")
                )
                VoiceStylePillButton(
                    label = "Живой",
                    selected = liveVoiceEnabled,
                    onClick = { onLiveVoiceChange(true) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("vot_sheet_voice_lively")
                )
            }

            if (liveVoiceEnabled && !hasOAuthToken) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            onDismiss()
                            onOpenSettings()
                        }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = null,
                        tint = StatusWarning,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Для живой озвучки нужен Yandex OAuth-токен (нажмите, чтобы открыть настройки)",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusWarning
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onAudioProxyChange(!audioProxyEnabled) }
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Прокси аудиопотока",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = audioProxyEnabled,
                    onCheckedChange = onAudioProxyChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.testTag("vot_sheet_audio_proxy_switch")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(12.dp))

            val primaryActionLabel = when (votState) {
                is VotState.Idle, is VotState.Error -> "Запустить перевод"
                is VotState.CreatingSession, is VotState.Requesting, is VotState.Waiting -> "Отменить"
                is VotState.Ready -> if (votEnabled) "Остановить озвучку" else "Включить озвучку"
            }
            val primaryActive = votState is VotState.Ready && votEnabled

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onToggleTranslation,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = if (primaryActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        contentColor = if (primaryActive) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("vot_sheet_primary_action")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Translate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = primaryActionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onRefreshTranslation,
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
                        .testTag("vot_sheet_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Перезапросить перевод",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
                        .testTag("vot_sheet_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Настройки Yandex VOT",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun VotVolumeSliderBlock(
    labelPrefix: String,
    value: Float,
    sliderTestTag: String,
    minusTestTag: String,
    plusTestTag: String,
    onValueChange: (Float) -> Unit,
    onCommit: () -> Unit
) {
    val pct = (value.coerceIn(0f, 1f) * 100f).roundToInt()
    val step = 0.05f

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "$labelPrefix: $pct%",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RoundStepButton(
                icon = Icons.Rounded.Remove,
                contentDescription = "Уменьшить $labelPrefix",
                enabled = value > 0.001f,
                onClick = {
                    onValueChange((value - step).coerceIn(0f, 1f))
                    onCommit()
                },
                modifier = Modifier.testTag(minusTestTag)
            )

            Slider(
                value = value.coerceIn(0f, 1f),
                onValueChange = onValueChange,
                onValueChangeFinished = onCommit,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.onSurface,
                    activeTrackColor = MaterialTheme.colorScheme.onSurface,
                    inactiveTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag(sliderTestTag)
            )

            Text(
                text = "$pct%",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier.width(42.dp)
            )

            RoundStepButton(
                icon = Icons.Rounded.Add,
                contentDescription = "Увеличить $labelPrefix",
                enabled = value < 0.999f,
                onClick = {
                    onValueChange((value + step).coerceIn(0f, 1f))
                    onCommit()
                },
                modifier = Modifier.testTag(plusTestTag)
            )
        }
    }
}

@Composable
private fun RoundStepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(48.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(
                        alpha = if (enabled) 1f else 0.45f
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.4f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun VoiceStylePillButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
    }
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val border = if (selected) {
        BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.8f))
    } else {
        null
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
        border = border,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
