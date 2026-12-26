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
import com.example.data.model.VideoItem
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

    private val historyAdapter = moshi.adapter<List<VideoItem>>(
        Types.newParameterizedType(List::class.java, VideoItem::class.java)
    )

    val settingsFlow: Flow<AppSettings> = context.newTubeDataStore.data.map { prefs ->
        AppSettings(
            defaultSourceLang = prefs[KEY_SOURCE_LANG] ?: "",
            defaultTargetLang = prefs[KEY_TARGET_LANG] ?: "ru",
            autoTranslate = prefs[KEY_AUTO_TRANSLATE] ?: false,
            liveVoice = prefs[KEY_LIVE_VOICE] ?: false,
            smartDucking = prefs[KEY_SMART_DUCKING] ?: true,
            duckingLevel = prefs[KEY_DUCKING_LEVEL] ?: 0.18f,
            originalVolume = prefs[KEY_ORIGINAL_VOLUME] ?: 0.25f,
            translationVolume = prefs[KEY_TRANSLATION_VOLUME] ?: 1.0f,
            workerBaseUrl = prefs[KEY_WORKER_URL]?.ifBlank { AppSettings.DEFAULT_VOT_BASE_URL }
                ?: AppSettings.DEFAULT_VOT_BASE_URL,
            yandexOAuthToken = prefs[KEY_YANDEX_OAUTH] ?: "",
            customHmacKey = prefs[KEY_HMAC_KEY]?.ifBlank { AppSettings.DEFAULT_HMAC_KEY }
                ?: AppSettings.DEFAULT_HMAC_KEY,
            componentVersion = prefs[KEY_COMPONENT_VERSION]?.ifBlank { AppSettings.DEFAULT_COMPONENT_VERSION }
                ?: AppSettings.DEFAULT_COMPONENT_VERSION,
            searchInstanceUrl = prefs[KEY_SEARCH_INSTANCE]?.ifBlank { AppSettings.DEFAULT_SEARCH_INSTANCE }
                ?: AppSettings.DEFAULT_SEARCH_INSTANCE
        )
    }

    val historyFlow: Flow<List<VideoItem>> = context.newTubeDataStore.data.map { prefs ->
        val raw = prefs[KEY_HISTORY_JSON].orEmpty()
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { historyAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
        }
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.newTubeDataStore.edit { prefs ->
            prefs[KEY_SOURCE_LANG] = settings.defaultSourceLang
            prefs[KEY_TARGET_LANG] = settings.defaultTargetLang
            prefs[KEY_AUTO_TRANSLATE] = settings.autoTranslate
            prefs[KEY_LIVE_VOICE] = settings.liveVoice
            prefs[KEY_SMART_DUCKING] = settings.smartDucking
            prefs[KEY_DUCKING_LEVEL] = settings.duckingLevel.coerceIn(0f, 1f)
            prefs[KEY_ORIGINAL_VOLUME] = settings.originalVolume.coerceIn(0f, 1f)
            prefs[KEY_TRANSLATION_VOLUME] = settings.translationVolume.coerceIn(0f, 1f)
            prefs[KEY_WORKER_URL] = settings.workerBaseUrl.trim()
                .ifBlank { AppSettings.DEFAULT_VOT_BASE_URL }
            prefs[KEY_YANDEX_OAUTH] = settings.yandexOAuthToken.trim()
            prefs[KEY_HMAC_KEY] = settings.customHmacKey.trim()
            prefs[KEY_COMPONENT_VERSION] = settings.componentVersion.trim()
                .ifBlank { AppSettings.DEFAULT_COMPONENT_VERSION }
            prefs[KEY_SEARCH_INSTANCE] = settings.searchInstanceUrl.trim()
                .ifBlank { AppSettings.DEFAULT_SEARCH_INSTANCE }
        }
    }

    suspend fun recordHistory(item: VideoItem) {
        context.newTubeDataStore.edit { prefs ->
            val current = prefs[KEY_HISTORY_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { historyAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
            }
            val updated = buildList {
                add(item.copy(timestampMs = System.currentTimeMillis()))
                addAll(current.filterNot { it.videoId == item.videoId })
            }.take(30)
            prefs[KEY_HISTORY_JSON] = historyAdapter.toJson(updated)
        }
    }

    suspend fun updateHistoryTranslationLang(videoId: String, lang: String) {
        context.newTubeDataStore.edit { prefs ->
            val current = prefs[KEY_HISTORY_JSON].orEmpty().let { raw ->
                if (raw.isBlank()) emptyList()
                else runCatching { historyAdapter.fromJson(raw).orEmpty() }.getOrDefault(emptyList())
            }
            val updated = current.map {
                if (it.videoId == videoId) it.copy(lastTranslatedLang = lang) else it
            }
            prefs[KEY_HISTORY_JSON] = historyAdapter.toJson(updated)
        }
    }

    suspend fun clearHistory() {
        context.newTubeDataStore.edit { prefs ->
            prefs.remove(KEY_HISTORY_JSON)
        }
    }

    companion object {
        private val KEY_SOURCE_LANG = stringPreferencesKey("source_lang")
        private val KEY_TARGET_LANG = stringPreferencesKey("target_lang")
        private val KEY_AUTO_TRANSLATE = booleanPreferencesKey("auto_translate")
        private val KEY_LIVE_VOICE = booleanPreferencesKey("live_voice")
        private val KEY_SMART_DUCKING = booleanPreferencesKey("smart_ducking")
        private val KEY_DUCKING_LEVEL = floatPreferencesKey("ducking_level")
        private val KEY_ORIGINAL_VOLUME = floatPreferencesKey("original_volume")
        private val KEY_TRANSLATION_VOLUME = floatPreferencesKey("translation_volume")
        private val KEY_WORKER_URL = stringPreferencesKey("worker_base_url")
        private val KEY_YANDEX_OAUTH = stringPreferencesKey("yandex_oauth_token")
        private val KEY_HMAC_KEY = stringPreferencesKey("custom_hmac_key")
        private val KEY_COMPONENT_VERSION = stringPreferencesKey("component_version")
        private val KEY_SEARCH_INSTANCE = stringPreferencesKey("search_instance_url")
        private val KEY_HISTORY_JSON = stringPreferencesKey("history_json")
    }
}
