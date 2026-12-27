package com.example.data.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppSettings
import com.example.data.model.DownloadedAudio
import com.example.data.model.SubscribedChannel
import com.example.data.model.ThemeMode
import com.example.data.model.VideoItem
import com.example.data.model.YouTubeAccount
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.newTubeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "newtube_vot_prefs"
)

class PreferencesStore(private val context: Context) {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val videoListAdapter = moshi.adapter<List<VideoItem>>(
        Types.newParameterizedType(List::class.java, VideoItem::class.java)
    )
    private val subsAdapter = moshi.adapter<List<SubscribedChannel>>(
        Types.newParameterizedType(List::class.java, SubscribedChannel::class.java)
    )
    private val downloadsAdapter = moshi.adapter<List<DownloadedAudio>>(
        Types.newParameterizedType(List::class.java, DownloadedAudio::class.java)
    )
    private val stringsAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )

    val settingsFlow: Flow<AppSettings> = context.newTubeDataStore.data.map { prefs ->
        val themeStr = prefs[KEY_THEME_MODE] ?: ThemeMode.DARK.name
        val themeMode = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.DARK)
        AppSettings(
            themeMode = themeMode,
            defaultSourceLang = prefs[KEY_SOURCE_LANG] ?: "",
            defaultTargetLang = prefs[KEY_TARGET_LANG] ?: "ru",
            autoTranslate = prefs[KEY_AUTO_TRANSLATE] ?: false,
            liveVoice = prefs[KEY_LIVE_VOICE] ?: false,
            smartDucking = prefs[KEY_SMART_DUCKING] ?: true,
            duckingLevel = prefs[KEY_DUCKING_LEVEL] ?: 0.18f,
            originalVolume = prefs[KEY_ORIGINAL_VOLUME] ?: 0.25f,
            translationVolume = prefs[KEY_TRANSLATION_VOLUME] ?: 1.0f,
            sponsorBlockEnabled = prefs[KEY_SPONSOR_BLOCK] ?: true,
            returnDislikeEnabled = prefs[KEY_RYD] ?: true,
            deArrowEnabled = prefs[KEY_DEARROW] ?: true,
            hideShorts = prefs[KEY_HIDE_SHORTS] ?: true,
            workerBaseUrl = prefs[KEY_WORKER_URL]?.ifBlank { AppSettings.DEFAULT_VOT_BASE_URL }
                ?: AppSettings.DEFAULT_VOT_BASE_URL,
            audioProxyEnabled = prefs[KEY_AUDIO_PROXY] ?: false,
            yandexOAuthToken = prefs[KEY_YANDEX_OAUTH] ?: "",
            customHmacKey = prefs[KEY_HMAC_KEY]?.ifBlank { AppSettings.DEFAULT_HMAC_KEY }
                ?: AppSettings.DEFAULT_HMAC_KEY,
            componentVersion = prefs[KEY_COMPONENT_VERSION]?.ifBlank { AppSettings.DEFAULT_COMPONENT_VERSION }
                ?: AppSettings.DEFAULT_COMPONENT_VERSION,
            searchInstanceUrl = prefs[KEY_SEARCH_INSTANCE]?.ifBlank { AppSettings.DEFAULT_SEARCH_INSTANCE }
                ?: AppSettings.DEFAULT_SEARCH_INSTANCE
        )
    }

    val historyFlow: Flow<List<VideoItem>> = decodeListFlow(KEY_HISTORY_JSON) {
        videoListAdapter.fromJson(it).orEmpty()
    }

    val watchLaterFlow: Flow<List<VideoItem>> = decodeListFlow(KEY_WATCH_LATER_JSON) {
        videoListAdapter.fromJson(it).orEmpty()
    }

    val likedVideosFlow: Flow<List<VideoItem>> = decodeListFlow(KEY_LIKED_JSON) {
        videoListAdapter.fromJson(it).orEmpty()
    }

    val subscriptionsFlow: Flow<List<SubscribedChannel>> = decodeListFlow(KEY_SUBS_JSON) {
        subsAdapter.fromJson(it).orEmpty()
    }

    val downloadsFlow: Flow<List<DownloadedAudio>> = decodeListFlow(KEY_DOWNLOADS_JSON) {
        downloadsAdapter.fromJson(it).orEmpty()
    }

    val searchHistoryFlow: Flow<List<String>> = decodeListFlow(KEY_SEARCH_HISTORY_JSON) {
        stringsAdapter.fromJson(it).orEmpty()
    }

    val accountFlow: Flow<YouTubeAccount> = context.newTubeDataStore.data.map { prefs ->
        YouTubeAccount(
            isSignedIn = prefs[KEY_ACCOUNT_SIGNED_IN] ?: false,
            displayName = prefs[KEY_ACCOUNT_NAME].orEmpty(),
            handle = prefs[KEY_ACCOUNT_HANDLE].orEmpty(),
            avatarUrl = prefs[KEY_ACCOUNT_AVATAR].orEmpty()
        )
    }

    private fun <T> decodeListFlow(
        key: Preferences.Key<String>,
        decoder: (String) -> List<T>
    ): Flow<List<T>> = context.newTubeDataStore.data.map { prefs ->
        val raw = prefs[key].orEmpty()
        if (raw.isBlank()) emptyList() else runCatching { decoder(raw) }.getOrDefault(emptyList())
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.newTubeDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = settings.themeMode.name
            prefs[KEY_SOURCE_LANG] = settings.defaultSourceLang
            prefs[KEY_TARGET_LANG] = settings.defaultTargetLang
            prefs[KEY_AUTO_TRANSLATE] = settings.autoTranslate
            prefs[KEY_LIVE_VOICE] = settings.liveVoice
            prefs[KEY_SMART_DUCKING] = settings.smartDucking
            prefs[KEY_DUCKING_LEVEL] = settings.duckingLevel.coerceIn(0f, 1f)
            prefs[KEY_ORIGINAL_VOLUME] = settings.originalVolume.coerceIn(0f, 1f)
            prefs[KEY_TRANSLATION_VOLUME] = settings.translationVolume.coerceIn(0f, 1f)
            prefs[KEY_SPONSOR_BLOCK] = settings.sponsorBlockEnabled
            prefs[KEY_RYD] = settings.returnDislikeEnabled
            prefs[KEY_DEARROW] = settings.deArrowEnabled
            prefs[KEY_HIDE_SHORTS] = settings.hideShorts
            prefs[KEY_WORKER_URL] = settings.workerBaseUrl.trim()
                .ifBlank { AppSettings.DEFAULT_VOT_BASE_URL }
            prefs[KEY_AUDIO_PROXY] = settings.audioProxyEnabled
            prefs[KEY_YANDEX_OAUTH] = settings.yandexOAuthToken.trim()
            prefs[KEY_HMAC_KEY] = settings.customHmacKey.trim()
                .ifBlank { AppSettings.DEFAULT_HMAC_KEY }
            prefs[KEY_COMPONENT_VERSION] = settings.componentVersion.trim()
                .ifBlank { AppSettings.DEFAULT_COMPONENT_VERSION }
            prefs[KEY_SEARCH_INSTANCE] = settings.searchInstanceUrl.trim()
                .ifBlank { AppSettings.DEFAULT_SEARCH_INSTANCE }
        }
    }

    suspend fun recordHistory(item: VideoItem) = updateVideoList(KEY_HISTORY_JSON, item, max = 50)

    suspend fun toggleWatchLater(item: VideoItem): Boolean {
        var added = false
        context.newTubeDataStore.edit { prefs ->
            val current = decodeVideos(prefs[KEY_WATCH_LATER_JSON])
            val exists = current.any { it.videoId == item.videoId }
            val updated = if (exists) {
                added = false
                current.filterNot { it.videoId == item.videoId }
            } else {
                added = true
                listOf(item.copy(timestampMs = System.currentTimeMillis())) + current
            }
            prefs[KEY_WATCH_LATER_JSON] = videoListAdapter.toJson(updated)
        }
        return added
    }

    suspend fun toggleLiked(item: VideoItem): Boolean {
        var liked = false
        context.newTubeDataStore.edit { prefs ->
            val current = decodeVideos(prefs[KEY_LIKED_JSON])
            val exists = current.any { it.videoId == item.videoId }
            val updated = if (exists) {
                liked = false
                current.filterNot { it.videoId == item.videoId }
            } else {
                liked = true
                listOf(item.copy(timestampMs = System.currentTimeMillis())) + current
            }
            prefs[KEY_LIKED_JSON] = videoListAdapter.toJson(updated)
        }
        return liked
    }

    suspend fun toggleSubscription(channel: SubscribedChannel): Boolean {
        var subscribed = false
        context.newTubeDataStore.edit { prefs ->
            val current = prefs[KEY_SUBS_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { subsAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
            }
            val exists = current.any { it.channelId == channel.channelId }
            val updated = if (exists) {
                subscribed = false
                current.filterNot { it.channelId == channel.channelId }
            } else {
                subscribed = true
                listOf(channel) + current
            }
            prefs[KEY_SUBS_JSON] = subsAdapter.toJson(updated)
        }
        return subscribed
    }

    suspend fun addDownload(item: DownloadedAudio) {
        context.newTubeDataStore.edit { prefs ->
            val current = prefs[KEY_DOWNLOADS_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { downloadsAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
            }
            val updated = listOf(item) + current.filterNot {
                it.videoId == item.videoId && it.language == item.language
            }
            prefs[KEY_DOWNLOADS_JSON] = downloadsAdapter.toJson(updated)
        }
    }

    suspend fun removeDownload(videoId: String, language: String) {
        context.newTubeDataStore.edit { prefs ->
            val current = prefs[KEY_DOWNLOADS_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { downloadsAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
            }
            val updated = current.filterNot { it.videoId == videoId && it.language == language }
            prefs[KEY_DOWNLOADS_JSON] = downloadsAdapter.toJson(updated)
        }
    }

    suspend fun recordSearchQuery(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        context.newTubeDataStore.edit { prefs ->
            val current = prefs[KEY_SEARCH_HISTORY_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { stringsAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
            }
            val updated = (listOf(clean) + current.filterNot { it.equals(clean, true) }).take(15)
            prefs[KEY_SEARCH_HISTORY_JSON] = stringsAdapter.toJson(updated)
        }
    }

    suspend fun removeSearchQuery(query: String) {
        context.newTubeDataStore.edit { prefs ->
            val current = prefs[KEY_SEARCH_HISTORY_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { stringsAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
            }
            prefs[KEY_SEARCH_HISTORY_JSON] = stringsAdapter.toJson(current.filterNot { it == query })
        }
    }

    suspend fun updateHistoryTranslationLang(videoId: String, lang: String) {
        context.newTubeDataStore.edit { prefs ->
            val updated = decodeVideos(prefs[KEY_HISTORY_JSON]).map {
                if (it.videoId == videoId) it.copy(lastTranslatedLang = lang) else it
            }
            prefs[KEY_HISTORY_JSON] = videoListAdapter.toJson(updated)
        }
    }

    suspend fun updateHistoryProgress(videoId: String, progress: Float) {
        context.newTubeDataStore.edit { prefs ->
            val clamped = progress.coerceIn(0f, 1f)
            val updated = decodeVideos(prefs[KEY_HISTORY_JSON]).map {
                if (it.videoId == videoId) it.copy(watchedProgress = clamped) else it
            }
            prefs[KEY_HISTORY_JSON] = videoListAdapter.toJson(updated)
        }
    }

    suspend fun clearHistory() {
        context.newTubeDataStore.edit { it.remove(KEY_HISTORY_JSON) }
    }

    suspend fun clearSearchHistory() {
        context.newTubeDataStore.edit { it.remove(KEY_SEARCH_HISTORY_JSON) }
    }

    suspend fun saveAccount(account: YouTubeAccount) {
        context.newTubeDataStore.edit { prefs ->
            prefs[KEY_ACCOUNT_SIGNED_IN] = account.isSignedIn
            prefs[KEY_ACCOUNT_NAME] = account.displayName
            prefs[KEY_ACCOUNT_HANDLE] = account.handle
            prefs[KEY_ACCOUNT_AVATAR] = account.avatarUrl
        }
    }

    suspend fun clearAccount() {
        context.newTubeDataStore.edit { prefs ->
            prefs.remove(KEY_ACCOUNT_SIGNED_IN)
            prefs.remove(KEY_ACCOUNT_NAME)
            prefs.remove(KEY_ACCOUNT_HANDLE)
            prefs.remove(KEY_ACCOUNT_AVATAR)
        }
    }

    private suspend fun updateVideoList(key: Preferences.Key<String>, item: VideoItem, max: Int) {
        context.newTubeDataStore.edit { prefs ->
            val current = decodeVideos(prefs[key])
            val prev = current.firstOrNull { it.videoId == item.videoId }
            val merged = item.copy(
                lastTranslatedLang = item.lastTranslatedLang ?: prev?.lastTranslatedLang,
                watchedProgress = maxOf(item.watchedProgress, prev?.watchedProgress ?: 0f),
                timestampMs = System.currentTimeMillis()
            )
            val updated = (listOf(merged) + current.filterNot { it.videoId == item.videoId }).take(max)
            prefs[key] = videoListAdapter.toJson(updated)
        }
    }

    private fun decodeVideos(raw: String?): List<VideoItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { videoListAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_SOURCE_LANG = stringPreferencesKey("source_lang")
        private val KEY_TARGET_LANG = stringPreferencesKey("target_lang")
        private val KEY_AUTO_TRANSLATE = booleanPreferencesKey("auto_translate")
        private val KEY_LIVE_VOICE = booleanPreferencesKey("live_voice")
        private val KEY_SMART_DUCKING = booleanPreferencesKey("smart_ducking")
        private val KEY_DUCKING_LEVEL = floatPreferencesKey("ducking_level")
        private val KEY_ORIGINAL_VOLUME = floatPreferencesKey("original_volume")
        private val KEY_TRANSLATION_VOLUME = floatPreferencesKey("translation_volume")
        private val KEY_SPONSOR_BLOCK = booleanPreferencesKey("sponsor_block_enabled")
        private val KEY_RYD = booleanPreferencesKey("ryd_enabled")
        private val KEY_DEARROW = booleanPreferencesKey("dearrow_enabled")
        private val KEY_HIDE_SHORTS = booleanPreferencesKey("hide_shorts")
        private val KEY_WORKER_URL = stringPreferencesKey("worker_base_url")
        private val KEY_AUDIO_PROXY = booleanPreferencesKey("audio_proxy_enabled")
        private val KEY_YANDEX_OAUTH = stringPreferencesKey("yandex_oauth_token")
        private val KEY_HMAC_KEY = stringPreferencesKey("custom_hmac_key")
        private val KEY_COMPONENT_VERSION = stringPreferencesKey("component_version")
        private val KEY_SEARCH_INSTANCE = stringPreferencesKey("search_instance_url")
        private val KEY_HISTORY_JSON = stringPreferencesKey("history_json")
        private val KEY_WATCH_LATER_JSON = stringPreferencesKey("watch_later_json")
        private val KEY_LIKED_JSON = stringPreferencesKey("liked_json")
        private val KEY_SUBS_JSON = stringPreferencesKey("subs_json")
        private val KEY_DOWNLOADS_JSON = stringPreferencesKey("downloads_json")
        private val KEY_SEARCH_HISTORY_JSON = stringPreferencesKey("search_history_json")
        private val KEY_ACCOUNT_SIGNED_IN = booleanPreferencesKey("yt_account_signed_in")
        private val KEY_ACCOUNT_NAME = stringPreferencesKey("yt_account_name")
        private val KEY_ACCOUNT_HANDLE = stringPreferencesKey("yt_account_handle")
        private val KEY_ACCOUNT_AVATAR = stringPreferencesKey("yt_account_avatar")
    }
}
