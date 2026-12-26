package com.example.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class VideoItem(
    val videoId: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val durationSeconds: Double = 0.0,
    val viewsText: String = "",
    val publishedText: String = "",
    val lastTranslatedLang: String? = null,
    val timestampMs: Long = System.currentTimeMillis()
) {
    val youtubeUrl: String
        get() = "https://youtu.be/$videoId"

    val watchUrl: String
        get() = "https://www.youtube.com/watch?v=$videoId"
}

enum class VotLanguage(val code: String, val labelRu: String, val shortCode: String) {
    AUTO("", "Авто", "AUTO"),
    RU("ru", "Русский", "RU"),
    EN("en", "Английский", "EN"),
    DE("de", "Немецкий", "DE"),
    FR("fr", "Французский", "FR"),
    ES("es", "Испанский", "ES"),
    IT("it", "Итальянский", "IT"),
    PT("pt", "Португальский", "PT"),
    JA("ja", "Японский", "JA"),
    KO("ko", "Корейский", "KO"),
    ZH("zh", "Китайский", "ZH"),
    UK("uk", "Украинский", "UK"),
    KK("kk", "Казахский", "KK"),
    TR("tr", "Турецкий", "TR"),
    AR("ar", "Арабский", "AR");

    companion object {
        val sourceOptions: List<VotLanguage> = listOf(
            AUTO, EN, DE, FR, ES, IT, PT, JA, KO, ZH, TR, AR, UK, KK, RU
        )

        val targetOptions: List<VotLanguage> = listOf(
            RU, EN, KK
        )

        fun fromCode(code: String): VotLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: AUTO
    }
}

sealed interface VotState {
    data object Idle : VotState
    data object CreatingSession : VotState
    data object Requesting : VotState
    data class Waiting(
        val remainingSeconds: Int?,
        val message: String,
        val attempt: Int = 1
    ) : VotState

    data class Ready(
        val audioUrl: String,
        val sourceLanguage: String,
        val targetLanguage: String,
        val durationSeconds: Double,
        val isLivelyVoice: Boolean = false,
        val subtitlesUrl: String? = null
    ) : VotState

    data class Error(
        val message: String,
        val code: String? = null,
        val canRetry: Boolean = true
    ) : VotState
}

@Immutable
data class SubtitleCue(
    val startSeconds: Double,
    val endSeconds: Double,
    val text: String
)

@Immutable
data class AudioMixSettings(
    val originalVolume: Float = 0.25f,
    val translationVolume: Float = 1.0f,
    val smartDucking: Boolean = true,
    val duckingLevel: Float = 0.18f,
    val playbackSpeed: Float = 1.0f,
    val votEnabled: Boolean = true,
    val subtitlesEnabled: Boolean = true
)

@Immutable
data class AppSettings(
    val defaultSourceLang: String = "",
    val defaultTargetLang: String = "ru",
    val autoTranslate: Boolean = false,
    val liveVoice: Boolean = false,
    val smartDucking: Boolean = true,
    val duckingLevel: Float = 0.18f,
    val originalVolume: Float = 0.25f,
    val translationVolume: Float = 1.0f,
    val workerBaseUrl: String = DEFAULT_VOT_BASE_URL,
    val yandexOAuthToken: String = "",
    val customHmacKey: String = DEFAULT_HMAC_KEY,
    val componentVersion: String = DEFAULT_COMPONENT_VERSION,
    val searchInstanceUrl: String = DEFAULT_SEARCH_INSTANCE
) {
    companion object {
        const val DEFAULT_VOT_BASE_URL = "https://api.browser.yandex.ru"
        const val DEFAULT_HMAC_KEY = "bt8xH3VOlb4mqf0nqAibnDOoiPlXsisf"
        const val DEFAULT_COMPONENT_VERSION = "26.4.1.1026"
        const val DEFAULT_SEARCH_INSTANCE = "https://www.youtube.com"
    }
}

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Success(val query: String, val items: List<VideoItem>) : SearchState
    data class Error(val query: String, val message: String) : SearchState
}

enum class AppTab {
    HOME, SETTINGS
}

sealed interface ActiveScreen {
    data object Main : ActiveScreen
    data class Player(val video: VideoItem, val autoStartTranslate: Boolean = false) : ActiveScreen
}
