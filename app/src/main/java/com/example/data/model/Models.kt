package com.example.data.model

import androidx.compose.runtime.Immutable

enum class ThemeMode(val labelRu: String) {
    SYSTEM("Системная"),
    DARK("Тёмная"),
    PURE_BLACK("Чёрная (AMOLED)"),
    LIGHT("Светлая")
}

@Immutable
data class VideoItem(
    val videoId: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val durationSeconds: Double = 0.0,
    val viewsText: String = "",
    val publishedText: String = "",
    val channelId: String = "",
    val channelAvatarUrl: String = "",
    val isLive: Boolean = false,
    val lastTranslatedLang: String? = null,
    val watchedProgress: Float = 0f,
    val timestampMs: Long = System.currentTimeMillis()
) {
    val youtubeUrl: String
        get() = "https://youtu.be/$videoId"

    val watchUrl: String
        get() = "https://www.youtube.com/watch?v=$videoId"
}

@Immutable
data class SubscribedChannel(
    val channelId: String,
    val name: String,
    val avatarUrl: String = "",
    val handle: String = "",
    val subscribedAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class YouTubeAccount(
    val isSignedIn: Boolean = false,
    val displayName: String = "",
    val handle: String = "",
    val avatarUrl: String = ""
)

@Immutable
data class SponsorSegment(
    val uuid: String,
    val startSeconds: Double,
    val endSeconds: Double,
    val category: String
) {
    val categoryLabelRu: String
        get() = when (category) {
            "sponsor" -> "спонсор"
            "selfpromo" -> "самореклама"
            "interaction" -> "призыв подписаться"
            "intro" -> "интро"
            "outro" -> "аутро"
            "preview" -> "анонс"
            "filler" -> "оффтоп"
            "music_offtopic" -> "не музыка"
            else -> category
        }
}

@Immutable
data class RydVotes(
    val likes: Long = 0,
    val dislikes: Long = 0,
    val rating: Double = 0.0
)

@Immutable
data class VideoDetails(
    val videoId: String,
    val title: String = "",
    val description: String = "",
    val channelName: String = "",
    val channelId: String = "",
    val channelAvatarUrl: String = "",
    val subscriberCountText: String = "",
    val viewCountText: String = "",
    val publishDateText: String = "",
    val likeCountText: String = "",
    val chapters: List<VideoChapter> = emptyList(),
    val relatedVideos: List<VideoItem> = emptyList(),
    val commentsContinuation: String? = null
)

@Immutable
data class VideoChapter(
    val title: String,
    val startSeconds: Double
)

@Immutable
data class VideoComment(
    val id: String,
    val author: String,
    val authorAvatarUrl: String,
    val text: String,
    val publishedText: String,
    val likeCountText: String,
    val isCreator: Boolean = false
)

@Immutable
data class DownloadedAudio(
    val videoId: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String,
    val language: String,
    val localPath: String,
    val sizeBytes: Long,
    val isLivelyVoice: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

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
        val targetOptions: List<VotLanguage> = listOf(RU, EN, KK)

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
    val subtitlesEnabled: Boolean = false
)

@Immutable
data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultSourceLang: String = "",
    val defaultTargetLang: String = "ru",
    val autoTranslate: Boolean = false,
    val liveVoice: Boolean = false,
    val smartDucking: Boolean = true,
    val duckingLevel: Float = 0.18f,
    val originalVolume: Float = 0.25f,
    val translationVolume: Float = 1.0f,
    val sponsorBlockEnabled: Boolean = true,
    val returnDislikeEnabled: Boolean = true,
    val deArrowEnabled: Boolean = true,
    val hideShorts: Boolean = true,
    val workerBaseUrl: String = DEFAULT_VOT_BASE_URL,
    val audioProxyEnabled: Boolean = false,
    val yandexOAuthToken: String = "",
    val customHmacKey: String = DEFAULT_HMAC_KEY,
    val componentVersion: String = DEFAULT_COMPONENT_VERSION,
    val searchInstanceUrl: String = DEFAULT_SEARCH_INSTANCE
) {
    companion object {
        const val DEFAULT_VOT_BASE_URL = "https://api.browser.yandex.ru"
        const val DEFAULT_AUDIO_PROXY_URL = "https://vot-worker.toil.cc"
        const val DEFAULT_HMAC_KEY = "bt8xH3VOlb4mqf0nqAibnDOoiPlXsisf"
        const val DEFAULT_COMPONENT_VERSION = "26.4.1.1026"
        const val DEFAULT_SEARCH_INSTANCE = "https://www.youtube.com"
    }
}

sealed interface FeedState {
    data object Loading : FeedState
    data class Success(val items: List<VideoItem>) : FeedState
    data class Error(val message: String) : FeedState
}

sealed interface SearchState {
    data object Idle : SearchState
    data object Loading : SearchState
    data class Success(val query: String, val items: List<VideoItem>) : SearchState
    data class Error(val query: String, val message: String) : SearchState
}

enum class AppTab {
    HOME, SUBSCRIPTIONS, DOWNLOADS, LIBRARY
}

sealed interface OverlayScreen {
    data object None : OverlayScreen
    data object Search : OverlayScreen
    data object Settings : OverlayScreen
    data object AccountLogin : OverlayScreen
    data class Channel(val channelId: String, val name: String, val avatarUrl: String) : OverlayScreen
}

enum class WatchPresentation {
    HIDDEN, EXPANDED, MINI
}
