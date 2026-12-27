package com.example.data.enhancements

import com.example.data.model.RydVotes
import com.example.data.model.SponsorSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Integrates NewTube's community enhancements:
 * - SponsorBlock (auto-skip sponsor, selfpromo, interaction, intro, outro segments)
 * - Return YouTube Dislike (estimated dislike counts & rating)
 * - DeArrow (clean non-clickbait titles)
 */
class EnhancementsService(private val httpClient: OkHttpClient) {

    suspend fun fetchSponsorSegments(
        videoId: String,
        categories: List<String> = DEFAULT_CATEGORIES
    ): List<SponsorSegment> = withContext(Dispatchers.IO) {
        val catsParam = categories.joinToString(",") { "\"$it\"" }
        val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=[$catsParam]"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val raw = resp.body?.string().orEmpty()
                val arr = JSONArray(raw)
                val out = mutableListOf<SponsorSegment>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val seg = obj.optJSONArray("segment") ?: continue
                    if (seg.length() < 2) continue
                    val start = seg.optDouble(0, -1.0)
                    val end = seg.optDouble(1, -1.0)
                    if (start >= 0 && end > start) {
                        out += SponsorSegment(
                            uuid = obj.optString("UUID"),
                            startSeconds = start,
                            endSeconds = end,
                            category = obj.optString("category", "sponsor")
                        )
                    }
                }
                out.sortedBy { it.startSeconds }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchDislikeVotes(videoId: String): RydVotes? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://returnyoutubedislikeapi.com/votes?videoId=$videoId")
            .header("User-Agent", UA)
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                RydVotes(
                    likes = json.optLong("likes", 0L),
                    dislikes = json.optLong("dislikes", 0L),
                    rating = json.optDouble("rating", 0.0)
                )
            }
        }.getOrNull()
    }

    suspend fun fetchDeArrowTitle(videoId: String): String? = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://sponsor.ajay.app/api/branding?videoID=$videoId")
            .header("User-Agent", UA)
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string().orEmpty())
                val titles = json.optJSONArray("titles") ?: return@use null
                for (i in 0 until titles.length()) {
                    val t = titles.optJSONObject(i) ?: continue
                    val title = t.optString("title").trim()
                    if (title.isNotEmpty() && (t.optBoolean("locked") || t.optInt("votes", 0) >= 0)) {
                        return@use title.removePrefix(">").trim()
                    }
                }
                null
            }
        }.getOrNull()
    }

    companion object {
        val DEFAULT_CATEGORIES = listOf("sponsor", "selfpromo", "interaction", "intro", "outro")
        private const val UA = "NewTubeVOT/2.0 (Android)"
    }
}
