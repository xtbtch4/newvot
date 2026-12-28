package com.example.data.youtube

import com.example.data.model.SubscribedChannel
import com.example.data.model.VideoChapter
import com.example.data.model.VideoComment
import com.example.data.model.VideoDetails
import com.example.data.model.VideoItem
import com.example.data.model.YouTubeAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Full YouTube Innertube + RSS + oEmbed data engine for NewTube VOT.
 * Provides live Home feed, Search with autocomplete, Watch page details
 * (description, chapters, related videos, comments), and Channel RSS feeds.
 */
class YouTubeMetadataService(private val httpClient: OkHttpClient) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val shortsDurationLimit = 62.0

    private val fallbackSearchInstances = listOf(
        "https://pipedapi.kavin.rocks",
        "https://pipedapi.adminforge.de",
        "https://inv.nadeko.net"
    )

    suspend fun fetchHomeFeed(
        hideShorts: Boolean,
        categoryQuery: String? = null
    ): Result<List<VideoItem>> = withContext(Dispatchers.IO) {
        if (!categoryQuery.isNullOrBlank()) {
            return@withContext searchVideos(categoryQuery, "", hideShorts)
        }

        val innertube = runCatching {
            val payload = innertubePayload()
                .put("browseId", "FEwhat_to_watch")
                .toString()
            val root = postInnertube("/youtubei/v1/browse?prettyPrint=false", payload)
            val videos = mutableListOf<VideoItem>()
            val seen = HashSet<String>()
            collectVideoRenderers(root, videos, seen, hideShorts, maxCount = 30)
            videos
        }

        val items = innertube.getOrNull().orEmpty()
        if (items.isNotEmpty()) {
            return@withContext Result.success(items)
        }

        // Signed-out Innertube FEwhat_to_watch sometimes returns empty shelves; fall back to live trending search
        searchVideos("trending tech science documentary", "", hideShorts)
    }

    suspend fun fetchSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val req = Request.Builder()
            .url("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=ru&q=$encoded")
            .header("User-Agent", DESKTOP_UA)
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = JSONArray(resp.body?.string().orEmpty())
                val suggestions = arr.optJSONArray(1) ?: return@use emptyList()
                buildList {
                    for (i in 0 until minOf(suggestions.length(), 8)) {
                        val s = suggestions.optString(i).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchVideoMetadata(videoId: String): VideoItem = withContext(Dispatchers.IO) {
        val watchUrl = "https://www.youtube.com/watch?v=$videoId"
        val encoded = URLEncoder.encode(watchUrl, StandardCharsets.UTF_8.name())
        val request = Request.Builder()
            .url("https://www.youtube.com/oembed?url=$encoded&format=json")
            .header("User-Agent", MOBILE_UA)
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("oEmbed HTTP ${response.code}")
                val json = JSONObject(response.body?.string().orEmpty())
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

    suspend fun fetchVideoDetails(videoId: String, hideShorts: Boolean): VideoDetails? =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = innertubePayload()
                    .put("videoId", videoId)
                    .toString()
                val root = postInnertube("/youtubei/v1/next?prettyPrint=false", payload)
                parseVideoDetails(videoId, root, hideShorts)
            }.getOrNull()
        }

    suspend fun fetchComments(continuationToken: String): List<VideoComment> =
        withContext(Dispatchers.IO) {
            if (continuationToken.isBlank()) return@withContext emptyList()
            runCatching {
                val payload = innertubePayload()
                    .put("continuation", continuationToken)
                    .toString()
                val root = postInnertube("/youtubei/v1/next?prettyPrint=false", payload)
                val out = mutableListOf<VideoComment>()
                collectComments(root, out, maxCount = 30)
                out
            }.getOrDefault(emptyList())
        }

    suspend fun fetchChannelFeed(
        channelId: String,
        fallbackName: String,
        hideShorts: Boolean = false
    ): List<VideoItem> = withContext(Dispatchers.IO) {
        if (channelId.isBlank()) return@withContext emptyList()

        // 1. Real YouTube channel Videos tab (sorted newest-first with real views & durations)
        val innertube = runCatching {
            val payload = innertubePayload()
                .put("browseId", channelId)
                .put("params", CHANNEL_VIDEOS_TAB_PARAMS)
                .toString()
            val root = postInnertube("/youtubei/v1/browse?prettyPrint=false", payload)
            val videos = mutableListOf<VideoItem>()
            val seen = HashSet<String>()
            collectVideoRenderers(root, videos, seen, hideShorts, maxCount = 30)
            videos.map { item ->
                if (item.channelName == "YouTube" && fallbackName.isNotBlank()) {
                    item.copy(channelName = fallbackName, channelId = channelId)
                } else if (item.channelId.isBlank()) {
                    item.copy(channelId = channelId)
                } else {
                    item
                }
            }
        }.getOrNull().orEmpty()

        if (innertube.isNotEmpty()) {
            return@withContext VideoSortUtils.sortVideos(innertube, VideoSortOrder.NEWEST)
        }

        // 2. Fallback: YouTube channel RSS feed (strictly chronological)
        val req = Request.Builder()
            .url("https://www.youtube.com/feeds/videos.xml?channel_id=$channelId")
            .header("User-Agent", DESKTOP_UA)
            .build()

        val rss = runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val xml = resp.body?.string().orEmpty()
                parseChannelRss(xml, channelId, fallbackName)
            }
        }.getOrDefault(emptyList())

        VideoSortUtils.sortVideos(rss, VideoSortOrder.NEWEST)
    }

    suspend fun searchVideos(
        query: String,
        preferredInstance: String,
        hideShorts: Boolean = true
    ): Result<List<VideoItem>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())

        val innertube = runCatching {
            val payload = innertubePayload()
                .put("query", trimmed)
                .put("params", "EgIQAQ==")
                .toString()
            val root = postInnertube("/youtubei/v1/search?prettyPrint=false", payload)
            val videos = mutableListOf<VideoItem>()
            val seen = HashSet<String>()
            collectVideoRenderers(root, videos, seen, hideShorts, maxCount = 25)
            videos
        }
        if (innertube.isSuccess) {
            val items = innertube.getOrNull().orEmpty()
            if (items.isNotEmpty()) return@withContext Result.success(items)
        }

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

        Result.failure(lastError ?: IllegalStateException("Серверы поиска временно недоступны"))
    }

    suspend fun fetchAccountProfile(): YouTubeAccount? = withContext(Dispatchers.IO) {
        if (!YouTubeAuthHelper.hasSessionCookies()) return@withContext null
        runCatching {
            val payload = innertubePayload().toString()
            val root = postInnertube("/youtubei/v1/account/account_menu?prettyPrint=false", payload)
            val header = findFirstObjectByKey(root, "activeAccountHeaderRenderer")
            val name = extractRunsText(header?.optJSONObject("accountName"))
            val handle = extractRunsText(header?.optJSONObject("channelHandle"))
                .ifBlank { extractRunsText(header?.optJSONObject("email")) }
            val thumbs = header?.optJSONObject("accountPhoto")?.optJSONArray("thumbnails")
            val avatar = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
            YouTubeAccount(
                isSignedIn = true,
                displayName = name.ifBlank { "Аккаунт YouTube" },
                handle = handle,
                avatarUrl = avatar
            )
        }.getOrElse {
            YouTubeAccount(isSignedIn = true, displayName = "Аккаунт YouTube")
        }
    }

    suspend fun fetchAccountSubscriptions(): List<SubscribedChannel> = withContext(Dispatchers.IO) {
        if (!YouTubeAuthHelper.hasSessionCookies()) return@withContext emptyList()
        runCatching {
            val payload = innertubePayload()
                .put("browseId", "FEchannels")
                .toString()
            val root = postInnertube("/youtubei/v1/browse?prettyPrint=false", payload)
            val channels = mutableListOf<SubscribedChannel>()
            val seen = HashSet<String>()
            collectChannelRenderers(root, channels, seen, maxCount = 60)
            channels
        }.getOrDefault(emptyList())
    }

    suspend fun fetchAccountSubscriptionsFeed(hideShorts: Boolean): List<VideoItem> =
        withContext(Dispatchers.IO) {
            if (!YouTubeAuthHelper.hasSessionCookies()) return@withContext emptyList()
            runCatching {
                val payload = innertubePayload()
                    .put("browseId", "FEsubscriptions")
                    .toString()
                val root = postInnertube("/youtubei/v1/browse?prettyPrint=false", payload)
                val out = mutableListOf<VideoItem>()
                val seen = HashSet<String>()
                collectVideoRenderers(root, out, seen, hideShorts, maxCount = 30)
                out
            }.getOrDefault(emptyList())
        }

    private fun collectChannelRenderers(
        node: Any?,
        out: MutableList<SubscribedChannel>,
        seen: MutableSet<String>,
        maxCount: Int
    ) {
        if (out.size >= maxCount || node == null) return
        when (node) {
            is JSONObject -> {
                val cr = node.optJSONObject("channelRenderer")
                    ?: node.optJSONObject("gridChannelRenderer")
                if (cr != null) {
                    val channelId = cr.optString("channelId")
                        .ifBlank {
                            cr.optJSONObject("navigationEndpoint")
                                ?.optJSONObject("browseEndpoint")
                                ?.optString("browseId").orEmpty()
                        }
                    val name = extractRunsText(cr.optJSONObject("title"))
                    val thumbs = cr.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                    val rawAvatar = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                    val avatar = if (rawAvatar.startsWith("//")) "https:$rawAvatar" else rawAvatar
                    if (channelId.isNotBlank() && name.isNotBlank() && seen.add(channelId)) {
                        out += SubscribedChannel(
                            channelId = channelId,
                            name = name,
                            avatarUrl = avatar
                        )
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectChannelRenderers(node.opt(keys.next()), out, seen, maxCount)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectChannelRenderers(node.opt(i), out, seen, maxCount)
                }
            }
        }
    }

    private fun innertubePayload(): JSONObject = JSONObject().put(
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

    private fun postInnertube(path: String, jsonBody: String): JSONObject {
        val builder = Request.Builder()
            .url("https://www.youtube.com$path")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .header("User-Agent", DESKTOP_UA)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7")

        YouTubeAuthHelper.buildAuthHeaders().forEach { (k, v) ->
            builder.header(k, v)
        }

        httpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) error("YouTube HTTP ${response.code}")
            return JSONObject(response.body?.string().orEmpty())
        }
    }

    private fun parseVideoDetails(
        videoId: String,
        root: JSONObject,
        hideShorts: Boolean
    ): VideoDetails {
        var title = ""
        var description = ""
        var channelName = ""
        var channelId = ""
        var channelAvatar = ""
        var subscriberCount = ""
        var viewCount = ""
        var publishDate = ""
        var likeCount = ""
        val chapters = mutableListOf<VideoChapter>()
        var commentsCont: String? = null

        val primary = findFirstObjectByKey(root, "videoPrimaryInfoRenderer")
        if (primary != null) {
            title = extractRunsText(primary.optJSONObject("title"))
            viewCount = primary.optJSONObject("viewCount")
                ?.optJSONObject("videoViewCountRenderer")
                ?.optJSONObject("viewCount")
                ?.let { extractRunsText(it) }
                .orEmpty()
            publishDate = primary.optJSONObject("dateText")?.optString("simpleText").orEmpty()
            val likeBtn = findFirstObjectByKey(primary, "segmentedLikeDislikeButtonViewModel")
            if (likeBtn != null) {
                likeCount = findFirstStringByKey(likeBtn, "title").orEmpty()
            }
        }

        val secondary = findFirstObjectByKey(root, "videoSecondaryInfoRenderer")
        if (secondary != null) {
            val owner = secondary.optJSONObject("owner")?.optJSONObject("videoOwnerRenderer")
            if (owner != null) {
                channelName = extractRunsText(owner.optJSONObject("title"))
                channelId = owner.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")
                    .orEmpty()
                val thumbs = owner.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                channelAvatar = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                subscriberCount = extractRunsText(owner.optJSONObject("subscriberCountText"))
            }
            description = extractRunsText(secondary.optJSONObject("attributedDescription"))
                .ifBlank { secondary.optJSONObject("attributedDescription")?.optString("content").orEmpty() }
                .ifBlank { extractRunsText(secondary.optJSONObject("description")) }
        }

        // Chapters from description timestamps if present
        val chapterRegex = Regex("(?m)^(\\d{1,2}:\\d{2}(?::\\d{2})?)\\s+[-–—]?\\s*(.{2,70})$")
        chapterRegex.findAll(description).forEach { match ->
            val sec = parseDurationText(match.groupValues[1])
            val label = match.groupValues[2].trim()
            if (label.isNotEmpty() && chapters.none { it.startSeconds == sec }) {
                chapters += VideoChapter(title = label, startSeconds = sec)
            }
        }

        // Comments continuation token
        val results = findFirstObjectByKey(root, "itemSectionRenderer")
        if (results != null && results.optString("sectionIdentifier") == "comment-item-section") {
            commentsCont = findFirstStringByKey(results, "token")
        }
        if (commentsCont == null) {
            val sec = findCommentsSection(root)
            if (sec != null) {
                commentsCont = findFirstStringByKey(sec, "token")
            }
        }

        // Related videos
        val related = mutableListOf<VideoItem>()
        val seen = hashSetOf(videoId)
        val secondaryResults = findFirstObjectByKey(root, "secondaryResults")
        if (secondaryResults != null) {
            collectVideoRenderers(secondaryResults, related, seen, hideShorts, maxCount = 18)
        }

        return VideoDetails(
            videoId = videoId,
            title = title,
            description = description,
            channelName = channelName,
            channelId = channelId,
            channelAvatarUrl = channelAvatar,
            subscriberCountText = subscriberCount,
            viewCountText = viewCount,
            publishDateText = publishDate,
            likeCountText = likeCount,
            chapters = chapters.take(30),
            relatedVideos = related,
            commentsContinuation = commentsCont
        )
    }

    private fun findCommentsSection(node: Any?): JSONObject? {
        when (node) {
            is JSONObject -> {
                if (node.optString("sectionIdentifier") == "comment-item-section") return node
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = findCommentsSection(node.opt(keys.next()))
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findCommentsSection(node.opt(i))
                    if (found != null) return found
                }
            }
        }
        return null
    }

    private fun collectComments(node: Any?, out: MutableList<VideoComment>, maxCount: Int) {
        if (out.size >= maxCount || node == null) return
        when (node) {
            is JSONObject -> {
                val cr = node.optJSONObject("commentRenderer")
                if (cr != null) {
                    val id = cr.optString("commentId").ifBlank { out.size.toString() }
                    val author = extractRunsText(cr.optJSONObject("authorText"))
                    val text = extractRunsText(cr.optJSONObject("contentText"))
                    val published = extractRunsText(cr.optJSONObject("publishedTimeText"))
                    val likes = cr.optJSONObject("voteCount")?.optString("simpleText").orEmpty()
                    val thumbs = cr.optJSONObject("authorThumbnail")?.optJSONArray("thumbnails")
                    val avatar = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                    val isCreator = cr.optBoolean("authorIsChannelOwner", false)
                    if (text.isNotBlank()) {
                        out += VideoComment(
                            id = id,
                            author = author.ifBlank { "Пользователь" },
                            authorAvatarUrl = avatar,
                            text = text,
                            publishedText = published,
                            likeCountText = likes,
                            isCreator = isCreator
                        )
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectComments(node.opt(keys.next()), out, maxCount)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectComments(node.opt(i), out, maxCount)
                }
            }
        }
    }

    private fun findFirstObjectByKey(node: Any?, keyName: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                if (node.has(keyName) && node.optJSONObject(keyName) != null) {
                    return node.optJSONObject(keyName)
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = findFirstObjectByKey(node.opt(keys.next()), keyName)
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findFirstObjectByKey(node.opt(i), keyName)
                    if (found != null) return found
                }
            }
        }
        return null
    }

    private fun findFirstStringByKey(node: Any?, keyName: String): String? {
        when (node) {
            is JSONObject -> {
                val value = node.optString(keyName)
                if (value.isNotBlank() && node.opt(keyName) is String) return value
                val keys = node.keys()
                while (keys.hasNext()) {
                    val found = findFirstStringByKey(node.opt(keys.next()), keyName)
                    if (found != null) return found
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val found = findFirstStringByKey(node.opt(i), keyName)
                    if (found != null) return found
                }
            }
        }
        return null
    }

    private fun collectVideoRenderers(
        node: Any?,
        out: MutableList<VideoItem>,
        seen: MutableSet<String>,
        hideShorts: Boolean,
        maxCount: Int
    ) {
        if (out.size >= maxCount || node == null) return
        when (node) {
            is JSONObject -> {
                val vr = node.optJSONObject("videoRenderer")
                    ?: node.optJSONObject("compactVideoRenderer")
                    ?: node.optJSONObject("gridVideoRenderer")
                    ?: node.optJSONObject("playlistVideoRenderer")
                if (vr != null) {
                    parseVideoRenderer(vr, hideShorts)?.let { item ->
                        if (seen.add(item.videoId)) out += item
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    if (key == "trackingParams" || key == "clickTrackingParams" || key == "reelShelfRenderer") continue
                    collectVideoRenderers(node.opt(key), out, seen, hideShorts, maxCount)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectVideoRenderers(node.opt(i), out, seen, hideShorts, maxCount)
                }
            }
        }
    }

    private fun parseVideoRenderer(vr: JSONObject, hideShorts: Boolean): VideoItem? {
        val videoId = vr.optString("videoId").takeIf { it.length == 11 } ?: return null
        val title = extractRunsText(vr.optJSONObject("title")).ifBlank { return null }
        val channelObj = vr.optJSONObject("ownerText")
            ?: vr.optJSONObject("longBylineText")
            ?: vr.optJSONObject("shortBylineText")
        val channel = extractRunsText(channelObj).ifBlank { "YouTube" }
        val channelId = channelObj?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
            ?.optString("browseId")
            .orEmpty()
        val lengthText = vr.optJSONObject("lengthText")?.let {
            it.optString("simpleText").ifBlank { extractRunsText(it) }
        }.orEmpty()
        val durationSec = parseDurationText(lengthText)
        val isShortUrl = vr.optJSONObject("navigationEndpoint")
            ?.optJSONObject("commandMetadata")
            ?.optJSONObject("webCommandMetadata")
            ?.optString("url")
            ?.contains("/shorts/") == true
        if (hideShorts && (isShortUrl || (durationSec in 1.0..shortsDurationLimit))) {
            return null
        }

        val isLive = lengthText.equals("LIVE", true) ||
            vr.optJSONArray("badges")?.toString()?.contains("LIVE", true) == true
        val viewsText = vr.optJSONObject("shortViewCountText")?.let {
            it.optString("simpleText").ifBlank { extractRunsText(it) }
        }.orEmpty()
        val published = vr.optJSONObject("publishedTimeText")?.optString("simpleText").orEmpty()
        val thumbs = vr.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumbUrl = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url")
            ?.takeIf { it.startsWith("https://") }
            ?: YouTubeUrlParser.thumbnailUrl(videoId)
        val avatarThumbs = vr.optJSONObject("channelThumbnailSupportedRenderers")
            ?.optJSONObject("channelThumbnailWithLinkRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val avatarUrl = avatarThumbs?.optJSONObject(avatarThumbs.length() - 1)?.optString("url").orEmpty()

        return VideoItem(
            videoId = videoId,
            title = title,
            channelName = channel,
            thumbnailUrl = thumbUrl,
            durationSeconds = durationSec,
            viewsText = viewsText,
            publishedText = published,
            channelId = channelId,
            channelAvatarUrl = avatarUrl,
            isLive = isLive
        )
    }

    private fun parseChannelRss(xml: String, channelId: String, fallbackName: String): List<VideoItem> {
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        parser.setInput(StringReader(xml))

        val out = mutableListOf<VideoItem>()
        var inEntry = false
        var currentTag = ""
        var videoId = ""
        var title = ""
        var author = fallbackName
        var published = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.orEmpty()
                    if (currentTag == "entry") {
                        inEntry = true
                        videoId = ""
                        title = ""
                        author = fallbackName
                        published = ""
                    }
                }
                XmlPullParser.TEXT -> {
                    val txt = parser.text.orEmpty().trim()
                    if (inEntry && txt.isNotEmpty()) {
                        when (currentTag) {
                            "videoId" -> videoId = txt
                            "title" -> if (title.isEmpty()) title = txt
                            "name" -> author = txt
                            "published" -> published = txt.take(10)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "entry" && inEntry) {
                        inEntry = false
                        if (videoId.length == 11 && title.isNotBlank()) {
                            out += VideoItem(
                                videoId = videoId,
                                title = title,
                                channelName = author,
                                channelId = channelId,
                                thumbnailUrl = YouTubeUrlParser.thumbnailUrl(videoId),
                                publishedText = published
                            )
                        }
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }
        return out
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
        for (p in parts) total = total * 60L + p
        return total.toDouble()
    }

    private fun searchPiped(baseUrl: String, encodedQuery: String): List<VideoItem> {
        val req = Request.Builder()
            .url("$baseUrl/search?q=$encodedQuery&filter=videos")
            .header("User-Agent", MOBILE_UA)
            .build()

        httpClient.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("Piped HTTP ${response.code}")
            val items = JSONObject(response.body?.string().orEmpty()).optJSONArray("items") ?: JSONArray()
            val out = mutableListOf<VideoItem>()
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i) ?: continue
                if (obj.optString("type") != "stream") continue
                val url = obj.optString("url")
                val videoId = YouTubeUrlParser.extractVideoId("https://youtube.com$url") ?: continue
                out += VideoItem(
                    videoId = videoId,
                    title = obj.optString("title"),
                    channelName = obj.optString("uploaderName"),
                    thumbnailUrl = obj.optString("thumbnail")
                        .ifBlank { YouTubeUrlParser.thumbnailUrl(videoId) },
                    durationSeconds = obj.optDouble("duration", 0.0),
                    viewsText = formatViews(obj.optLong("views", -1L)),
                    publishedText = obj.optString("uploadedDate")
                )
            }
            return out
        }
    }

    private fun searchInvidious(baseUrl: String, encodedQuery: String): List<VideoItem> {
        val req = Request.Builder()
            .url("$baseUrl/api/v1/search?q=$encodedQuery&type=video")
            .header("User-Agent", MOBILE_UA)
            .build()

        httpClient.newCall(req).execute().use { response ->
            if (!response.isSuccessful) error("Invidious HTTP ${response.code}")
            val items = JSONArray(response.body?.string().orEmpty())
            val out = mutableListOf<VideoItem>()
            for (i in 0 until items.length()) {
                val obj = items.optJSONObject(i) ?: continue
                val videoId = obj.optString("videoId").takeIf { it.length == 11 } ?: continue
                val thumbs = obj.optJSONArray("videoThumbnails")
                val thumbUrl = thumbs?.optJSONObject(0)?.optString("url")
                    ?.takeIf { it.startsWith("https://") }
                    ?: YouTubeUrlParser.thumbnailUrl(videoId)
                out += VideoItem(
                    videoId = videoId,
                    title = obj.optString("title"),
                    channelName = obj.optString("author"),
                    thumbnailUrl = thumbUrl,
                    durationSeconds = obj.optDouble("lengthSeconds", 0.0),
                    viewsText = formatViews(obj.optLong("viewCount", -1L)),
                    publishedText = obj.optString("publishedText")
                )
            }
            return out
        }
    }

    private fun formatViews(views: Long): String {
        if (views < 0) return ""
        return when {
            views >= 1_000_000_000L -> String.format("%.1f млрд", views / 1_000_000_000.0)
            views >= 1_000_000L -> String.format("%.1f млн", views / 1_000_000.0)
            views >= 1_000L -> String.format("%.1f тыс.", views / 1_000.0)
            else -> "$views"
        }
    }

    companion object {
        // Base64 protobuf for YouTube channel "Videos" tab
        private const val CHANNEL_VIDEOS_TAB_PARAMS = "EgZ2aWRlb3PyBgQKAjoA"
        private const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
    }
}
