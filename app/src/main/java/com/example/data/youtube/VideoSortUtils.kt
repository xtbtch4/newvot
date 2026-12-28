package com.example.data.youtube

import com.example.data.model.VideoItem
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

enum class VideoSortOrder(val labelRu: String) {
    NEWEST("Новые"),
    OLDEST("Старые"),
    POPULAR("Популярные")
}

object VideoSortUtils {

    private val numberRegex = Regex("(\\d+(?:[.,]\\d+)?)")
    private val isoDateRegex = Regex("(\\d{4}-\\d{2}-\\d{2})(?:[T ](\\d{2}:\\d{2}(?::\\d{2})?))?")

    fun sortVideos(items: List<VideoItem>, order: VideoSortOrder): List<VideoItem> {
        if (items.size <= 1) return items
        return when (order) {
            VideoSortOrder.NEWEST -> items.sortedBy { parseAgeSeconds(it.publishedText) }
            VideoSortOrder.OLDEST -> items.sortedByDescending { item ->
                val age = parseAgeSeconds(item.publishedText)
                if (age == Long.MAX_VALUE) -1L else age
            }
            VideoSortOrder.POPULAR -> items.sortedByDescending { parseViewCount(it.viewsText) }
        }
    }

    /**
     * Converts ISO dates ("2026-12-26") or relative YouTube dates ("2 дня назад", "4 года назад",
     * "3 weeks ago") into approximate age in seconds (smaller = newer). Unknown dates return Long.MAX_VALUE.
     */
    fun parseAgeSeconds(raw: String): Long {
        val text = raw.trim().lowercase(Locale.ROOT)
        if (text.isEmpty()) return Long.MAX_VALUE

        // 1. ISO date / timestamp from YouTube RSS feeds
        val isoMatch = isoDateRegex.find(text)
        if (isoMatch != null) {
            val datePart = isoMatch.groupValues[1]
            val timePart = isoMatch.groupValues[2]
            val pattern = if (timePart.length >= 8) "yyyy-MM-dd HH:mm:ss"
            else if (timePart.length >= 5) "yyyy-MM-dd HH:mm"
            else "yyyy-MM-dd"
            val value = if (timePart.isNotEmpty()) "$datePart $timePart" else datePart
            val parsedMs = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(value)?.time
            }.getOrNull()
            if (parsedMs != null) {
                return ((System.currentTimeMillis() - parsedMs) / 1000L).coerceAtLeast(0L)
            }
        }

        // 2. Immediate / live / today / yesterday indicators
        if (text.contains("только что") || text.contains("just now") ||
            text.contains("прямо сейчас") || text.contains("сейчас в эфире") ||
            text.contains("live now") || text == "в эфире"
        ) {
            return 0L
        }
        if (text.contains("сегодня") || text.contains("today")) {
            return 43_200L
        }
        if (text.contains("вчера") || text.contains("yesterday")) {
            return 86_400L
        }

        // 3. Relative numbers + unit (Russian + English)
        val num = numberRegex.find(text)?.groupValues?.get(1)
            ?.replace(',', '.')
            ?.toDoubleOrNull()
            ?: return Long.MAX_VALUE

        val unitSeconds: Long = when {
            text.contains("сек") || text.contains("second") -> 1L
            text.contains("мин") || text.contains("minute") -> 60L
            text.contains("час") || text.contains("hour") -> 3_600L
            text.contains("дн") || text.contains("ден") || text.contains("суток") || text.contains("day") -> 86_400L
            text.contains("нед") || text.contains("week") -> 7L * 86_400L
            text.contains("мес") || text.contains("month") -> 30L * 86_400L
            Regex("(^|[^\\p{L}])(год|года|годов|лет|г\\.|year|years)([^\\p{L}]|$)").containsMatchIn(text) -> 365L * 86_400L
            else -> return Long.MAX_VALUE
        }

        return (num * unitSeconds).toLong().coerceAtLeast(0L)
    }

    /**
     * Parses YouTube view count strings such as "4,9 млн просмотров", "250 тыс.", "1.2M views".
     */
    fun parseViewCount(raw: String): Long {
        val text = raw.trim().lowercase(Locale.ROOT).replace('\u00A0', ' ')
        if (text.isEmpty()) return -1L

        val multiplier = when {
            text.contains("млрд") || Regex("\\b[0-9.,]+\\s*b\\b").containsMatchIn(text) -> 1_000_000_000.0
            text.contains("млн") || Regex("\\b[0-9.,]+\\s*m\\b").containsMatchIn(text) -> 1_000_000.0
            text.contains("тыс") || Regex("\\b[0-9.,]+\\s*k\\b").containsMatchIn(text) -> 1_000.0
            else -> 1.0
        }

        if (multiplier > 1.0) {
            val num = numberRegex.find(text)?.groupValues?.get(1)
                ?.replace(',', '.')
                ?.toDoubleOrNull() ?: return -1L
            return (num * multiplier).toLong()
        }

        val digits = text.filter { it.isDigit() }
        return digits.toLongOrNull() ?: -1L
    }
}
