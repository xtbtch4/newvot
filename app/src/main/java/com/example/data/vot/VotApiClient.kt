package com.example.data.vot

import com.example.data.model.AppSettings
import com.example.data.model.SubtitleCue
import com.example.data.model.VotState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Yandex Voice-Over Translation (VOT) client ported from YaVoT v1.1.4 (YouTube-VOT-v3).
 * Uses exact session creation headers (X-Ya-Summary-Token), token format, protobuf wire flags,
 * STATUS_SESSION_REQUIRED auto-retry, timing policy, and optional YaVoT proxy wrapping.
 */
class VotApiClient(private val httpClient: OkHttpClient) {

    private data class CachedSession(
        val uuid: String,
        val secretKey: String,
        val expiresAtEpochSec: Long,
        val baseUrl: String
    )

    @Volatile
    private var cachedSession: CachedSession? = null

    private val protoMediaType = "application/x-protobuf".toMediaType()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val random = SecureRandom()

    fun translateVideoFlow(
        videoUrl: String,
        videoTitle: String,
        durationSeconds: Double,
        sourceLanguage: String,
        targetLanguage: String,
        useLivelyVoice: Boolean,
        bypassCache: Boolean,
        settings: AppSettings
    ): Flow<VotState> = flow {
        val baseUrl = normalizeBaseUrl(settings.workerBaseUrl)
        val useProxy = !baseUrl.contains("api.browser.yandex.ru", ignoreCase = true)
        val proxyAudioStream = settings.audioProxyEnabled || useProxy
        val audioProxyBaseUrl = if (useProxy) baseUrl else AppSettings.DEFAULT_AUDIO_PROXY_URL
        val hmacKey = settings.customHmacKey.trim().ifBlank { AppSettings.DEFAULT_HMAC_KEY }
        val componentVersion = settings.componentVersion.trim()
            .ifBlank { AppSettings.DEFAULT_COMPONENT_VERSION }
        val oauthToken = settings.yandexOAuthToken.trim()
        val effectiveLiveVoice = useLivelyVoice && oauthToken.isNotBlank()

        val activeSession = ensureSession(baseUrl, useProxy, hmacKey, componentVersion)
        if (activeSession.isFailure) {
            emit(
                VotState.Error(
                    message = activeSession.exceptionOrNull()?.message
                        ?: "Не удалось создать сессию Yandex VOT",
                    code = "SESSION_ERROR"
                )
            )
            return@flow
        }

        var session = activeSession.getOrThrow()
        var currentLiveVoice = effectiveLiveVoice
        var fellBackToStandard = false
        var attempt = 1
        var sessionRetries = 0
        var transientErrors = 0
        val maxAttempts = 60

        while (currentCoroutineContext().isActive && attempt <= maxAttempts) {
            if (attempt == 1) {
                emit(VotState.Requesting)
            }

            val path = "/video-translation/translate"
            val bodyBytes = ProtobufCodec.encodeTranslationRequest(
                url = videoUrl,
                firstRequest = attempt == 1,
                durationSeconds = durationSeconds,
                sourceLanguage = sourceLanguage,
                responseLanguage = targetLanguage,
                forceSourceLang = sourceLanguage.isNotBlank(),
                bypassCache = bypassCache && attempt == 1,
                useLivelyVoice = currentLiveVoice,
                videoTitle = videoTitle
            )

            val tokenData = "${session.uuid}:$path:$componentVersion"
            val tokenSign = hmacSha256Hex(hmacKey, tokenData.toByteArray(StandardCharsets.UTF_8))
            val headers = linkedMapOf(
                "Accept" to "application/x-protobuf",
                "Accept-Language" to targetLanguage.ifBlank { "ru" },
                "Content-Type" to "application/x-protobuf",
                "User-Agent" to buildUserAgent(componentVersion),
                "Pragma" to "no-cache",
                "Cache-Control" to "no-cache",
                "Vtrans-Signature" to hmacSha256Hex(hmacKey, bodyBytes),
                "Sec-Vtrans-Token" to "$tokenSign:$tokenData",
                "Sec-Vtrans-Sk" to session.secretKey
            )
            if (oauthToken.isNotBlank() && currentLiveVoice) {
                headers["Authorization"] = "OAuth $oauthToken"
            }

            val responseOutcome = executeProtobufPost(baseUrl, path, bodyBytes, headers, useProxy, componentVersion)
            if (responseOutcome.isFailure) {
                val errMsg = responseOutcome.exceptionOrNull()?.message
                    ?: "Ошибка сети при обращении к Yandex VOT"
                val isTransient = !errMsg.contains("HTTP 401") &&
                    !errMsg.contains("HTTP 403") &&
                    !errMsg.contains("HTTP 404")
                if (isTransient && transientErrors < 3) {
                    transientErrors++
                    emit(
                        VotState.Waiting(
                            remainingSeconds = null,
                            message = "Повторяем запрос к Yandex VOT ($transientErrors/3)…",
                            attempt = attempt
                        )
                    )
                    delay(4_000L)
                    continue
                }
                emit(
                    VotState.Error(
                        message = errMsg,
                        code = "HTTP_ERROR"
                    )
                )
                return@flow
            }
            transientErrors = 0

            val proto = ProtobufCodec.decodeTranslationResponse(responseOutcome.getOrThrow())
            when (proto.status) {
                STATUS_FINISHED -> {
                    if (proto.url.isNotBlank()) {
                        val audioUrl = if (proxyAudioStream) toProxyAudioUrl(audioProxyBaseUrl, proto.url) else proto.url
                        val subtitlesUrl = fetchSubtitleUrlSafe(
                            baseUrl = baseUrl,
                            useProxy = useProxy,
                            videoUrl = videoUrl,
                            targetLanguage = targetLanguage,
                            hmacKey = hmacKey,
                            session = session,
                            componentVersion = componentVersion
                        )
                        emit(
                            VotState.Ready(
                                audioUrl = audioUrl,
                                sourceLanguage = proto.language.ifBlank { sourceLanguage.ifBlank { "en" } },
                                targetLanguage = targetLanguage,
                                durationSeconds = if (proto.duration > 0) proto.duration else durationSeconds,
                                isLivelyVoice = currentLiveVoice,
                                subtitlesUrl = subtitlesUrl
                            )
                        )
                    } else if (currentLiveVoice && !fellBackToStandard) {
                        fellBackToStandard = true
                        currentLiveVoice = false
                        attempt = 1
                        emit(VotState.Waiting(null, "Живой голос недоступен — пробуем стандартный…", attempt))
                        delay(1_000L)
                        continue
                    } else {
                        emit(
                            VotState.Error(
                                message = proto.message.ifBlank { "Сервер вернул готовый статус без ссылки на аудио." },
                                code = proto.code.ifBlank { "EMPTY_URL" }
                            )
                        )
                    }
                    return@flow
                }

                STATUS_SESSION_REQUIRED -> {
                    if (sessionRetries >= 2) {
                        emit(
                            VotState.Error(
                                message = "Сессия Yandex VOT отклонена сервером (status=7).",
                                code = "SESSION_REQUIRED"
                            )
                        )
                        return@flow
                    }
                    sessionRetries++
                    cachedSession = null
                    emit(VotState.CreatingSession)
                    val refreshed = ensureSession(baseUrl, useProxy, hmacKey, componentVersion)
                    if (refreshed.isFailure) {
                        emit(
                            VotState.Error(
                                message = refreshed.exceptionOrNull()?.message
                                    ?: "Не удалось обновить сессию Yandex VOT",
                                code = "SESSION_REFRESH_ERROR"
                            )
                        )
                        return@flow
                    }
                    session = refreshed.getOrThrow()
                }

                STATUS_WAITING, STATUS_LONG_WAITING, STATUS_PART_CONTENT, STATUS_AUDIO_REQUESTED -> {
                    val eta = proto.remainingTime.takeIf { it > 0 }
                    val msg = when {
                        proto.message.isNotBlank() -> proto.message
                        proto.status == STATUS_LONG_WAITING -> "Яндекс создаёт перевод длинного видео (может занять пару минут)…"
                        proto.status == STATUS_AUDIO_REQUESTED -> "Синтезируем аудиодорожку…"
                        proto.status == STATUS_PART_CONTENT -> "Перевод частично готов, завершаем…"
                        attempt >= 2 -> "Свежее видео ещё не в кэше — Яндекс генерирует озвучку…"
                        else -> "Готовим закадровую озвучку…"
                    }
                    emit(VotState.Waiting(remainingSeconds = eta, message = msg, attempt = attempt))
                    val delaySec = pollDelaySeconds(proto.remainingTime)
                    delay(delaySec * 1000L)
                    attempt++
                }

                else -> {
                    if (currentLiveVoice && !fellBackToStandard) {
                        fellBackToStandard = true
                        currentLiveVoice = false
                        attempt = 1
                        emit(
                            VotState.Waiting(
                                remainingSeconds = null,
                                message = "Живой голос недоступен для этого видео — пробуем стандартный…",
                                attempt = attempt
                            )
                        )
                        delay(1_000L)
                        continue
                    }
                    emit(
                        VotState.Error(
                            message = formatVotErrorMessage(proto.message, proto.code, proto.status),
                            code = proto.code.ifBlank { "STATUS_${proto.status}" }
                        )
                    )
                    return@flow
                }
            }
        }

        emit(
            VotState.Error(
                message = "Превышено время ожидания перевода. Попробуйте снова чуть позже.",
                code = "TIMEOUT"
            )
        )
    }.flowOn(Dispatchers.IO)

    private fun formatVotErrorMessage(rawMessage: String, code: String, status: Int): String {
        val c = code.lowercase(Locale.ROOT)
        return when {
            rawMessage.isNotBlank() -> rawMessage
            c.contains("live") -> "Прямые трансляции пока не поддерживаются для перевода."
            c.contains("too_long") || c.contains("duration") -> "Видео слишком длинное для автоматического перевода."
            c.contains("speech") || c.contains("no_audio") -> "В этом видео не найдена речь для перевода."
            c.contains("language") -> "Язык этого видео пока не поддерживается Yandex VOT."
            else -> "Перевод недоступен для этого видео (status=$status)."
        }
    }

    suspend fun loadSubtitleCues(subtitlesUrl: String): List<SubtitleCue> {
        val req = Request.Builder()
            .url(subtitlesUrl)
            .header("Accept", "*/*")
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val text = response.body?.string().orEmpty().trim()
                if (text.startsWith("{")) {
                    parseYandexJsonSubtitles(text)
                } else {
                    parseWebVttSubtitles(text)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun ensureSession(
        baseUrl: String,
        useProxy: Boolean,
        hmacKey: String,
        componentVersion: String
    ): Result<CachedSession> {
        val nowSec = System.currentTimeMillis() / 1000L
        val existing = cachedSession
        if (existing != null && existing.baseUrl == baseUrl && existing.expiresAtEpochSec > nowSec + 60) {
            return Result.success(existing)
        }

        val uuid = generateHexUuid()
        val path = "/session/create"
        val bodyBytes = ProtobufCodec.encodeSessionRequest(uuid = uuid, module = "video-translation")
        val tokenData = "$uuid:$path:$componentVersion"
        val tokenSign = hmacSha256Hex(hmacKey, tokenData.toByteArray(StandardCharsets.UTF_8))

        val headers = linkedMapOf(
            "Accept" to "application/x-protobuf",
            "Content-Type" to "application/x-protobuf",
            "User-Agent" to buildUserAgent(componentVersion),
            "X-Ya-Summary-Token" to "$tokenSign:$tokenData",
            "X-Ya-Summary-Sk" to ""
        )

        val response = executeProtobufPost(baseUrl, path, bodyBytes, headers, useProxy, componentVersion)
        if (response.isFailure) return Result.failure(response.exceptionOrNull()!!)

        return runCatching {
            val parsed = ProtobufCodec.decodeSessionResponse(response.getOrThrow())
            if (parsed.secretKey.isBlank()) {
                error("Пустой secretKey от сервера Yandex VOT")
            }
            val ttl = if (parsed.expires > 0) parsed.expires.toLong() else 3600L
            CachedSession(
                uuid = uuid,
                secretKey = parsed.secretKey,
                expiresAtEpochSec = nowSec + ttl,
                baseUrl = baseUrl
            ).also { cachedSession = it }
        }
    }

    private fun executeProtobufPost(
        baseUrl: String,
        path: String,
        bodyBytes: ByteArray,
        yandexHeaders: Map<String, String>,
        useProxy: Boolean,
        componentVersion: String
    ): Result<ByteArray> = runCatching {
        val requestBuilder = Request.Builder().url("$baseUrl$path")
        if (useProxy) {
            val jsonHeaders = JSONObject()
            yandexHeaders.forEach { (k, v) -> jsonHeaders.put(k, v) }
            val arr = JSONArray()
            for (b in bodyBytes) {
                arr.put(b.toInt() and 0xFF)
            }
            val payload = JSONObject()
                .put("headers", jsonHeaders)
                .put("body", arr)
                .toString()
            requestBuilder
                .post(payload.toRequestBody(jsonMediaType))
                .header("Accept", "application/x-protobuf")
                .header("Content-Type", "application/json")
                .header("User-Agent", buildUserAgent(componentVersion))
        } else {
            yandexHeaders.forEach { (k, v) -> requestBuilder.header(k, v) }
            requestBuilder.post(bodyBytes.toRequestBody(protoMediaType))
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            val raw = response.body?.bytes() ?: ByteArray(0)
            if (!response.isSuccessful) {
                val hint = when (response.code) {
                    401, 403 -> "Проверьте HMAC-ключ / OAuth-токен или укажите VOT Worker proxy."
                    404 -> "Endpoint не найден — проверьте адрес VOT Worker."
                    429 -> "Слишком много запросов, подождите немного."
                    else -> String(raw, StandardCharsets.UTF_8).take(140).ifBlank { response.message }
                }
                error("HTTP ${response.code}: $hint")
            }
            raw
        }
    }

    private fun fetchSubtitleUrlSafe(
        baseUrl: String,
        useProxy: Boolean,
        videoUrl: String,
        targetLanguage: String,
        hmacKey: String,
        session: CachedSession,
        componentVersion: String
    ): String? = runCatching {
        val path = "/video-subtitles/get-subtitles"
        val bodyBytes = ProtobufCodec.encodeSubtitlesRequest(videoUrl, targetLanguage)
        val tokenData = "${session.uuid}:$path:$componentVersion"
        val tokenSign = hmacSha256Hex(hmacKey, tokenData.toByteArray(StandardCharsets.UTF_8))
        val headers = linkedMapOf(
            "Accept" to "application/x-protobuf",
            "Content-Type" to "application/x-protobuf",
            "User-Agent" to buildUserAgent(componentVersion),
            "Vtrans-Signature" to hmacSha256Hex(hmacKey, bodyBytes),
            "Sec-Vtrans-Token" to "$tokenSign:$tokenData",
            "Sec-Vtrans-Sk" to session.secretKey
        )

        val raw = executeProtobufPost(baseUrl, path, bodyBytes, headers, useProxy, componentVersion).getOrNull()
            ?: return null
        val decoded = ProtobufCodec.decodeSubtitlesResponse(raw)
        val matching = decoded.subtitles.firstOrNull {
            it.translatedLanguage.equals(targetLanguage, ignoreCase = true) && it.translatedUrl.isNotBlank()
        } ?: decoded.subtitles.firstOrNull {
            it.language.equals(targetLanguage, ignoreCase = true) && it.url.isNotBlank()
        }
        matching?.translatedUrl?.ifBlank { matching.url }
            ?: decoded.subtitles.firstOrNull()?.let { it.translatedUrl.ifBlank { it.url } }
    }.getOrNull()

    private fun toProxyAudioUrl(proxyBaseUrl: String, originalUrl: String): String = runCatching {
        val uri = java.net.URI(originalUrl)
        val path = uri.rawPath.orEmpty().trimStart('/')
        val fileName = path.substringAfterLast('/', path)
        if (fileName.isBlank()) return originalUrl
        val query = uri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty()
        "$proxyBaseUrl/video-translation/audio-proxy/$fileName$query"
    }.getOrDefault(originalUrl)

    private fun pollDelaySeconds(serverRemainingSeconds: Int): Int {
        if (serverRemainingSeconds <= 0) return 10
        return serverRemainingSeconds.coerceIn(1, 15)
    }

    private fun normalizeBaseUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return AppSettings.DEFAULT_VOT_BASE_URL
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    private fun parseYandexJsonSubtitles(rawJson: String): List<SubtitleCue> {
        val root = JSONObject(rawJson)
        val subs = root.optJSONArray("subtitles") ?: JSONArray()
        val cues = mutableListOf<SubtitleCue>()
        for (i in 0 until subs.length()) {
            val obj = subs.optJSONObject(i) ?: continue
            val startMs = obj.optDouble("startMs", 0.0)
            val durationMs = obj.optDouble("durationMs", 2500.0)
            val text = obj.optString("text").trim()
            if (text.isNotEmpty()) {
                cues += SubtitleCue(
                    startSeconds = startMs / 1000.0,
                    endSeconds = (startMs + durationMs) / 1000.0,
                    text = text
                )
            }
        }
        return cues
    }

    private fun parseWebVttSubtitles(vtt: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val timeRegex = Regex("(\\d{2}:)?(\\d{2}):(\\d{2})[.,](\\d{3})\\s*-->\\s*(\\d{2}:)?(\\d{2}):(\\d{2})[.,](\\d{3})")
        val blocks = vtt.replace("\r\n", "\n").split("\n\n")
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (lines.size < 2) continue
            val timeIdx = lines.indexOfFirst { timeRegex.containsMatchIn(it) }
            if (timeIdx == -1) continue
            val match = timeRegex.find(lines[timeIdx]) ?: continue
            val start = parseTimestamp(match.groupValues[1], match.groupValues[2], match.groupValues[3], match.groupValues[4])
            val end = parseTimestamp(match.groupValues[5], match.groupValues[6], match.groupValues[7], match.groupValues[8])
            val text = lines.drop(timeIdx + 1).joinToString(" ").replace(Regex("<[^>]+>"), "").trim()
            if (text.isNotEmpty()) cues += SubtitleCue(start, end, text)
        }
        return cues
    }

    private fun parseTimestamp(hStr: String, mStr: String, sStr: String, msStr: String): Double {
        val h = hStr.trimEnd(':').toIntOrNull() ?: 0
        val m = mStr.toIntOrNull() ?: 0
        val s = sStr.toIntOrNull() ?: 0
        val ms = msStr.toIntOrNull() ?: 0
        return h * 3600.0 + m * 60.0 + s + ms / 1000.0
    }

    private fun generateHexUuid(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        val sb = StringBuilder(32)
        for (b in bytes) {
            sb.append(String.format(Locale.US, "%02X", b))
        }
        return sb.toString()
    }

    private fun hmacSha256Hex(key: String, data: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal(data)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            sb.append(String.format(Locale.US, "%02x", b))
        }
        return sb.toString()
    }

    private fun buildUserAgent(componentVersion: String): String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/147.0.0.0 YaBrowser/$componentVersion Yowser/2.5 Safari/537.36"

    companion object {
        const val STATUS_FINISHED = 1
        const val STATUS_WAITING = 2
        const val STATUS_LONG_WAITING = 3
        const val STATUS_PART_CONTENT = 5
        const val STATUS_AUDIO_REQUESTED = 6
        const val STATUS_SESSION_REQUIRED = 7
    }
}
