package com.example.data.youtube

import com.example.data.model.VideoItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Fetches real YouTube video metadata via oEmbed and searches videos directly through
 * YouTube Innertube (/youtubei/v1/search), falling back to Piped/Invidious if needed.
 */
class YouTubeMetadataService(private val httpClient: OkHttpClient) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val fallbackSearchInstances = listOf(
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de",
        "https://inv.nadeko.net"
    )

    suspend fun fetchVideoMetadata(videoId: String): VideoItem = withContext(Dispatchers.IO) {
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val encoded = URLEncoder.encode(watchUrl, StandardCharsets.UTF_8.name())
        val request = Request.Builder()
            .url("https://www.youtube.com/oembed?url=$encoded&format=json")
            .header("User-Agent", USER_AGENT)
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("oEmbed HTTP ${response.code}")
                val body = response.body?.string().orEmpty()
                val json = JSONObject(body)
                VideoItem(
                    videoId = videoId,
                    title = json.optString("title").ifBlank { "YouTube видео ($videoId)" },
                    channelName = json.optString("author_name").ifBlank { "YouTube" },
                    thumbnailUrl = json.optString("thumbnail_url")
                        .ifBlank { YouTubeUrlParser.thumbnailUrl(videoId) }
                )
            }
        }.getOrElse {
            VideoItem(
                videoId = videoId,
                title = "YouTube видео ($videoId)",
                channelName = "YouTube",
                thumbnailUrl = YouTubeUrlParser.thumbnailUrl(videoId)
            )
        }
    }

    suspend fun searchVideos(
        query: String,
        preferredInstance: String
    ): Result<List<VideoItem>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        // 1. Primary: Direct YouTube Innertube search (no third-party 403 blocks)
        val innertube = runCatching { searchYouTubeInnertube(trimmed) }
        if (innertube.isSuccess) {
            val items = innertube.getOrNull().orEmpty()
            if (items.isNotEmpty()) return@withContext Result.success(items)
        }

        // 2. Fallback: Configured or public Piped / Invidious instances
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val candidates = buildList {
            val cleanPreferred = preferredInstance.trim().trimEnd('/')
            if (cleanPreferred.startsWith("https://") &&
                !cleanPreferred.contains("youtube.com", ignoreCase = true)
            ) {
                add(cleanPreferred)
            }
            fallbackSearchInstances.forEach { if (it != cleanPreferred) add(it) }
        }

        var lastError: Throwable? = innertube.exceptionOrNull()
        for (base in candidates) {
            val result = runCatching {
                if (base.contains("piped", ignoreCase = true)) {
                    searchPiped(base, encoded)
                } else {
                    searchInvidious(base, encoded)
                }
            }
            if (result.isSuccess) {
                val list = result.getOrNull().orEmpty()
                if (list.isNotEmpty()) return@withContext Result.success(list)
            } else {
                lastError = result.exceptionOrNull()
            }
        }

        Result.failure(
            lastError ?: IllegalStateException("Серверы поиска временно недоступны")
        )
    }

    private fun searchYouTubeInnertube(query: String): List<VideoItem> {
        val bodyJson = JSONObject()
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "WEB")
                        .put("clientVersion", "2.20250401.00.00")
                        .put("hl", "ru")
                        .put("gl", "RU")
                )
            )
            .put("query", query)
            // Filter strictly to Videos (EgIQAQ==)
            .put("params", "EgIQAQ==")
            .toString()

        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/search?prettyPrint=false")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .header("User-Agent", DESKTOP_UA)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7")
            .build()

        httpClient.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("YouTube Search HTTP ${response.code}")
            val raw = response.body?.string().orEmpty()
            val root = JSONObject(raw)
            val videos = mutableListOf<VideoItem>()
            val seen = HashSet<String>()
            collectVideoRenderers(root, videos, seen)
            return videos.take(25)
        }
    }

    private fun collectVideoRenderers(
        node: Any?,
        out: MutableList<VideoItem>,
        seen: MutableSet<String>
    ) {
        if (out.size >= 25 || node == null) return
        when (node) {
            is JSONObject -> {
                val vr = node.optJSONObject("videoRenderer")
                if (vr != null) {
                    parseVideoRenderer(vr)?.let { item ->
                        if (seen.add(item.videoId)) {
                            out += item
                        }
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key == "trackingParams" || key == "clickTrackingParams") continue
                    collectVideoRenderers(node.opt(key), out, seen)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectVideoRenderers(node.opt(i), out, seen)
                }
            }
        }
    }

    private fun parseVideoRenderer(vr: JSONObject): VideoItem? {
        val videoId = vr.optString("videoId").takeIf { it.length == 11 } ?: return null
        val title = extractRunsText(vr.optJSONObject("title")).ifBlank { return null }
        val channel = extractRunsText(vr.optJSONObject("ownerText"))
            .ifBlank { extractRunsText(vr.optJSONObject("longBylineText")) }
            .ifBlank { "YouTube" }
        val lengthText = vr.optJSONObject("lengthText")?.optString("simpleText").orEmpty()
        val durationSec = parseDurationText(lengthText)
        val viewsText = vr.optJSONObject("shortViewCountText")?.let {
            it.optString("simpleText").ifBlank { extractRunsText(it) }
        }.orEmpty()
        val published = vr.optJSONObject("publishedTimeText")?.optString("simpleText").orEmpty()
        val thumbs = vr.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumbUrl = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url")
            ?.takeIf { it.startsWith("https://") }
            ?: YouTubeUrlParser.thumbnailUrl(videoId)

        return VideoItem(
            videoId = videoId,
            title = title,
            channelName = channel,
            thumbnailUrl = thumbUrl,
            durationSeconds = durationSec,
            viewsText = viewsText,
            publishedText = published
        )
    }

    private fun extractRunsText(obj: JSONObject?): String {
        if (obj == null) return ""
        val simple = obj.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val runs = obj.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().trim()
    }

    private fun parseDurationText(text: String): Double {
        if (text.isBlank() || !text.contains(':')) return 0.0
        val parts = text.trim().split(':').mapNotNull { it.toLongOrNull() }
        if (parts.isEmpty()) return 0.0
        var total = 0L
        for (p in parts) {
            total = total * 60L + p
        }
        return total.toDouble()
    }

    private fun searchPiped(baseUrl: String, encodedQuery: String): List<VideoItem> {
        val req = Request.Builder()
            .url("$baseUrl/search?q=$encodedQuery&filter=videos")
            .header("User-Agent", USER_AGENT)
            .build()

        httpClient.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("Piped HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            val root = JSONObject(body)
            val items = root.optJSONArray("items") ?: JSONArray()
            val out = mutableListOf<VideoItem>()
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i) ?: continue
                if (obj.optString("type") != "stream") continue
                val url = obj.optString("url")
                val videoId = YouTubeUrlParser.extractVideoId("https://youtube.com$url")
                    ?: continue
                val views = obj.optLong("views", -1L)
                out += VideoItem(
                    videoId = videoId,
                    title = obj.optString("title"),
                    channelName = obj.optString("uploaderName"),
                    thumbnailUrl = obj.optString("thumbnail")
                        .ifBlank { YouTubeUrlParser.thumbnailUrl(videoId) },
                    durationSeconds = obj.optDouble("duration", 0.0),
                    viewsText = formatViews(views),
                    publishedText = obj.optString("uploadedDate")
                )
            }
            return out
        }
    }

    private fun searchInvidious(baseUrl: String, encodedQuery: String): List<VideoItem> {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/search?q=$encodedQuery&type=video")
            .header("User-Agent", USER_AGENT)
            .build()

        httpClient.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("Invidious HTTP ${response.code}")
            val body = response.body?.string().orEmpty()
            val items = JSONArray(body)
            val out = mutableListOf<VideoItem>()
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i) ?: continue
                val videoId = obj.optString("videoId").takeIf { it.length == 11 } ?: continue
                val thumbs = obj.optJSONArray("videoThumbnails")
                val thumbUrl = thumbs?.optJSONObject(0)?.optString("url")
                    ?.takeIf { it.startsWith("https://") }
                    ?: YouTubeUrlParser.thumbnailUrl(videoId)
                val views = obj.optLong("viewCount", -1L)
                out += VideoItem(
                    videoId = videoId,
                    title = obj.optString("title"),
                    channelName = obj.optString("author"),
                    thumbnailUrl = thumbUrl,
                    durationSeconds = obj.optDouble("lengthSeconds", 0.0),
                    viewsText = formatViews(views),
                    publishedText = obj.optString("publishedText")
                )
            }
            return out
        }
    }

    private fun formatViews(views: Long): String {
        if (views < 0) return ""
        return when {
            views >= 1_000_000_000L -> String.format("%.1f млрд просмотров", views / 1_000_000_000.0)
            views >= 1_000_000L -> String.format("%.1f млн просмотров", views / 1_000_000.0)
            views >= 1_000L -> String.format("%.1f тыс. просмотров", views / 1_000.0)
            else -> "$views просмотров"
        }
    }

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
    }
}
