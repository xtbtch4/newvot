package com.example.data.youtube

/**
 * Extracts YouTube video IDs from watch URLs, youtu.be short links, shorts, embeds, or raw IDs.
 */
object YouTubeUrlParser {

    private val rawIdRegex = Regex("^[a-zA-Z0-9_-]{11}$")
    private val patterns = listOf(
        Regex("(?:youtube\\.com/watch\\?.*?v=|youtu\\.be/|youtube\\.com/embed/|youtube\\.com/shorts/|youtube\\.com/live/|music\\.youtube\\.com/watch\\?.*?v=)([a-zA-Z0-9_-]{11})"),
        Regex("[?&]v=([a-zA-Z0-9_-]{11})")
    )

    fun extractVideoId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        if (rawIdRegex.matches(trimmed)) return trimmed

        for (pattern in patterns) {
            val match = pattern.find(trimmed)
            if (match != null) {
                return match.groupValues[1]
            }
        }
        return null
    }

    fun isLikelyUrl(input: String): Boolean {
        val trimmed = input.trim().lowercase()
        return trimmed.startsWith("http://") ||
            trimmed.startsWith("https://") ||
            trimmed.contains("youtu.be/") ||
            trimmed.contains("youtube.com/") ||
            rawIdRegex.matches(input.trim())
    }

    fun thumbnailUrl(videoId: String): String =
        "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
}
