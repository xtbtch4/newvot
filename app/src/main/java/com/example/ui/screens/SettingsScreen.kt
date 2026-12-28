package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppSettings
import com.example.data.model.ThemeMode
import com.example.data.model.VotLanguage
import com.example.data.model.YouTubeAccount
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess

@Composable
fun SettingsScreen(
    currentSettings: AppSettings,
    historyCount: Int,
    searchHistoryCount: Int,
    onSave: (AppSettings) -> Unit,
    onClearHistory: () -> Unit,
    onClearSearchHistory: () -> Unit,
    onBack: () -> Unit,
    account: YouTubeAccount = YouTubeAccount(),
    isSyncingAccount: Boolean = false,
    onSignInAccount: () -> Unit = {},
    onSyncAccount: () -> Unit = {},
    onSignOutAccount: () -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit = {},
    onEnhancementFlagsChange: (sponsorBlock: Boolean, returnDislike: Boolean, deArrow: Boolean, hideShorts: Boolean) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    var themeMode by remember(currentSettings) { mutableStateOf(currentSettings.themeMode) }
    var sponsorBlockEnabled by remember(currentSettings) { mutableStateOf(currentSettings.sponsorBlockEnabled) }
    var returnDislikeEnabled by remember(currentSettings) { mutableStateOf(currentSettings.returnDislikeEnabled) }
    var deArrowEnabled by remember(currentSettings) { mutableStateOf(currentSettings.deArrowEnabled) }
    var hideShorts by remember(currentSettings) { mutableStateOf(currentSettings.hideShorts) }

    var sourceLang by remember(currentSettings) { mutableStateOf(currentSettings.defaultSourceLang) }
    var targetLang by remember(currentSettings) { mutableStateOf(currentSettings.defaultTargetLang) }
    var autoTranslate by remember(currentSettings) { mutableStateOf(currentSettings.autoTranslate) }
    var liveVoice by remember(currentSettings) { mutableStateOf(currentSettings.liveVoice) }
    var smartDucking by remember(currentSettings) { mutableStateOf(currentSettings.smartDucking) }
    var duckingLevel by remember(currentSettings) { mutableFloatStateOf(currentSettings.duckingLevel) }
    var workerBaseUrl by remember(currentSettings) { mutableStateOf(currentSettings.workerBaseUrl) }
    var oauthToken by remember(currentSettings) { mutableStateOf(currentSettings.yandexOAuthToken) }
    var customHmacKey by remember(currentSettings) { mutableStateOf(currentSettings.customHmacKey) }
    var componentVersion by remember(currentSettings) { mutableStateOf(currentSettings.componentVersion) }
    var searchInstanceUrl by remember(currentSettings) { mutableStateOf(currentSettings.searchInstanceUrl) }

    var savedBanner by remember { mutableStateOf(false) }
    var clearedBanner by remember { mutableStateOf(false) }

    LaunchedEffect(savedBanner) {
        if (savedBanner) {
            kotlinx.coroutines.delay(2500)
            savedBanner = false
        }
    }

    LaunchedEffect(clearedBanner) {
        if (clearedBanner) {
            kotlinx.coroutines.delay(2500)
            clearedBanner = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.player_back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // YouTube Account section
                item {
                    SettingsSectionCard(
                        icon = Icons.Rounded.AccountCircle,
                        title = "Аккаунт YouTube"
                    ) {
                        if (account.isSignedIn) {
                            Text(
                                text = buildString {
                                    append(account.displayName.ifBlank { "Аккаунт YouTube" })
                                    if (account.handle.isNotBlank()) append(" • ${account.handle}")
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Сессия активна — персонализированная лента, подписки и история синхронизируются.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusSuccess
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onSyncAccount,
                                    enabled = !isSyncingAccount,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(if (isSyncingAccount) "Синхронизация…" else "Синхронизировать")
                                }
                                OutlinedButton(
                                    onClick = onSignOutAccount,
                                    shape = MaterialTheme.shapes.small,
                                    border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Выйти", color = StatusError)
                                }
                            }
                        } else {
                            Text(
                                text = "Привяжите свой аккаунт Google/YouTube как в NewTube, чтобы получить свои подписки, рекомендации и историю.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onSignInAccount,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_sign_in_youtube_button")
                            ) {
                                Icon(Icons.Rounded.AccountCircle, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Войти в аккаунт YouTube")
                            }
                        }
                    }
                }

                // Appearance / Theme section
                item {
                    SettingsSectionCard(
                        icon = Icons.Rounded.Palette,
                        title = "Оформление"
                    ) {
                        Text(
                            text = "Тема приложения",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = themeMode == mode,
                                    onClick = {
                                        themeMode = mode
                                        onThemeModeChange(mode)
                                    },
                                    label = { Text(mode.labelRu) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.secondary
                                    ),
                                    modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // NewTube Enhancements section
                item {
                    SettingsSectionCard(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Дополнения NewTube"
                    ) {
                        SettingsSwitchRow(
                            title = "SponsorBlock",
                            subtitle = "Автоматически пропускать рекламу и интеграции",
                            checked = sponsorBlockEnabled,
                            onCheckedChange = {
                                sponsorBlockEnabled = it
                                onEnhancementFlagsChange(it, returnDislikeEnabled, deArrowEnabled, hideShorts)
                            }
                        )
                        SettingsSwitchRow(
                            title = "Return YouTube Dislike",
                            subtitle = "Показывать количество дизлайков и актуальные лайки",
                            checked = returnDislikeEnabled,
                            onCheckedChange = {
                                returnDislikeEnabled = it
                                onEnhancementFlagsChange(sponsorBlockEnabled, it, deArrowEnabled, hideShorts)
                            }
                        )
                        SettingsSwitchRow(
                            title = "DeArrow",
                            subtitle = "Заменять кликбейтные заголовки на нейтральные",
                            checked = deArrowEnabled,
                            onCheckedChange = {
                                deArrowEnabled = it
                                onEnhancementFlagsChange(sponsorBlockEnabled, returnDislikeEnabled, it, hideShorts)
                            }
                        )
                        SettingsSwitchRow(
                            title = "Скрывать Shorts",
                            subtitle = "Убирать короткие вертикальные ролики из ленты и поиска",
                            checked = hideShorts,
                            onCheckedChange = {
                                hideShorts = it
                                onEnhancementFlagsChange(sponsorBlockEnabled, returnDislikeEnabled, deArrowEnabled, it)
                            }
                        )
                    }
                }

                // Translation section
                item {
                    SettingsSectionCard(
                        icon = Icons.Rounded.Translate,
                        title = stringResource(R.string.settings_section_translation)
                    ) {
                        Text(
                            text = stringResource(R.string.player_target_lang),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VotLanguage.targetOptions.forEach { lang ->
                                FilterChip(
                                    selected = targetLang == lang.code,
                                    onClick = { targetLang = lang.code },
                                    label = { Text(lang.labelRu) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.secondary
                                    )
                                )
                            }
                        }
                        SettingsSwitchRow(
                            title = stringResource(R.string.settings_auto_translate),
                            subtitle = stringResource(R.string.settings_auto_translate_desc),
                            checked = autoTranslate,
                            onCheckedChange = { autoTranslate = it }
                        )
                        SettingsSwitchRow(
                            title = stringResource(R.string.player_live_voice),
                            subtitle = stringResource(R.string.settings_oauth_desc),
                            checked = liveVoice,
                            onCheckedChange = { liveVoice = it }
                        )
                    }
                }

                // Audio section
                item {
                    SettingsSectionCard(
                        icon = Icons.Rounded.Tune,
                        title = stringResource(R.string.settings_section_audio)
                    ) {
                        SettingsSwitchRow(
                            title = stringResource(R.string.player_ducking_title),
                            subtitle = stringResource(R.string.player_ducking_desc),
                            checked = smartDucking,
                            onCheckedChange = { smartDucking = it }
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_duck_level),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${(duckingLevel * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Slider(
                                value = duckingLevel,
                                onValueChange = { duckingLevel = it },
                                valueRange = 0f..0.6f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.secondary,
                                    activeTrackColor = MaterialTheme.colorScheme.secondary,
                                    inactiveTrackColor = MaterialTheme.colorScheme.outline
                                )
                            )
                        }
                    }
                }

                // Connection section
                item {
                    SettingsSectionCard(
                        icon = Icons.Rounded.Dns,
                        title = stringResource(R.string.settings_section_connection)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_worker_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = workerBaseUrl,
                            onValueChange = { workerBaseUrl = it },
                            label = { Text(stringResource(R.string.settings_worker_url)) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_worker_url_input"),
                            shape = MaterialTheme.shapes.small,
                            colors = textFieldColors()
                        )
                        OutlinedTextField(
                            value = customHmacKey,
                            onValueChange = { customHmacKey = it },
                            label = { Text("HMAC-ключ Yandex VOT (для прямого API)") },
                            placeholder = { Text("Оставьте пустым для Worker proxy") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.Key,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_hmac_input"),
                            shape = MaterialTheme.shapes.small,
                            colors = textFieldColors()
                        )
                        OutlinedTextField(
                            value = componentVersion,
                            onValueChange = { componentVersion = it },
                            label = { Text("Версия компонента YaBrowser") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            colors = textFieldColors()
                        )
                        OutlinedTextField(
                            value = oauthToken,
                            onValueChange = { oauthToken = it },
                            label = { Text(stringResource(R.string.settings_oauth_token)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_oauth_input"),
                            shape = MaterialTheme.shapes.small,
                            colors = textFieldColors()
                        )
                        OutlinedButton(
                            onClick = {
                                workerBaseUrl = AppSettings.DEFAULT_VOT_BASE_URL
                                customHmacKey = AppSettings.DEFAULT_HMAC_KEY
                                componentVersion = AppSettings.DEFAULT_COMPONENT_VERSION
                                searchInstanceUrl = AppSettings.DEFAULT_SEARCH_INSTANCE
                            },
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.settings_reset_defaults))
                        }
                    }
                }

                // Search instance section
                item {
                    SettingsSectionCard(
                        icon = Icons.Rounded.Search,
                        title = stringResource(R.string.settings_section_search)
                    ) {
                        OutlinedTextField(
                            value = searchInstanceUrl,
                            onValueChange = { searchInstanceUrl = it },
                            label = { Text(stringResource(R.string.settings_search_instance)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            colors = textFieldColors()
                        )
                    }
                }

                // Save button
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onSave(
                                    currentSettings.copy(
                                        themeMode = themeMode,
                                        sponsorBlockEnabled = sponsorBlockEnabled,
                                        returnDislikeEnabled = returnDislikeEnabled,
                                        deArrowEnabled = deArrowEnabled,
                                        hideShorts = hideShorts,
                                        defaultSourceLang = sourceLang,
                                        defaultTargetLang = targetLang,
                                        autoTranslate = autoTranslate,
                                        liveVoice = liveVoice,
                                        smartDucking = smartDucking,
                                        duckingLevel = duckingLevel,
                                        workerBaseUrl = workerBaseUrl.trim()
                                            .ifBlank { AppSettings.DEFAULT_VOT_BASE_URL },
                                        yandexOAuthToken = oauthToken.trim(),
                                        customHmacKey = customHmacKey.trim(),
                                        componentVersion = componentVersion.trim()
                                            .ifBlank { AppSettings.DEFAULT_COMPONENT_VERSION },
                                        searchInstanceUrl = searchInstanceUrl.trim()
                                            .ifBlank { AppSettings.DEFAULT_SEARCH_INSTANCE }
                                    )
                                )
                                savedBanner = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("save_settings_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.settings_save), style = MaterialTheme.typography.labelLarge)
                        }

                        if (savedBanner) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusSuccess,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.settings_saved),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StatusSuccess
                                )
                            }
                        }
                    }
                }

                // Data section
                item {
                    SettingsSectionCard(
                        icon = Icons.Rounded.DeleteOutline,
                        title = stringResource(R.string.settings_section_data)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onClearHistory()
                                clearedBanner = true
                            },
                            enabled = historyCount > 0,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, StatusError.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("clear_history_button")
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = if (historyCount > 0) StatusError else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${stringResource(R.string.settings_clear_history)} ($historyCount)",
                                color = if (historyCount > 0) StatusError else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                onClearSearchHistory()
                                clearedBanner = true
                            },
                            enabled = searchHistoryCount > 0,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("clear_search_history_button")
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Очистить историю поиска ($searchHistoryCount)",
                                color = if (searchHistoryCount > 0) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (clearedBanner) {
                            Text(
                                text = stringResource(R.string.settings_history_cleared),
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusSuccess
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                checkedTrackColor = MaterialTheme.colorScheme.secondary
            )
        )
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.secondary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedLabelColor = MaterialTheme.colorScheme.secondary,
    cursorColor = MaterialTheme.colorScheme.secondary
)
