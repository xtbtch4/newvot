package com.example.data.vot

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Minimal zero-dependency Protocol Buffers wire encoder and decoder for the
 * Yandex Voice-Over Translation (VOT) API messages.
 */
object ProtobufCodec {

    private const val WIRE_VARINT = 0
    private const val WIRE_64BIT = 1
    private const val WIRE_LENGTH_DELIMITED = 2
    private const val WIRE_32BIT = 5

    class Writer {
        private val out = ByteArrayOutputStream()

        fun writeVarint(value: Long) {
            var v = value
            while ((v and 0x7FL.inv()) != 0L) {
                out.write(((v and 0x7FL) or 0x80L).toInt())
                v = v ushr 7
            }
            out.write((v and 0x7FL).toInt())
        }

        private fun writeTag(fieldNumber: Int, wireType: Int) {
            writeVarint(((fieldNumber shl 3) or wireType).toLong())
        }

        fun writeString(fieldNumber: Int, value: String) {
            if (value.isEmpty()) return
            val bytes = value.toByteArray(StandardCharsets.UTF_8)
            writeBytes(fieldNumber, bytes)
        }

        fun writeBytes(fieldNumber: Int, bytes: ByteArray) {
            writeTag(fieldNumber, WIRE_LENGTH_DELIMITED)
            writeVarint(bytes.size.toLong())
            out.write(bytes)
        }

        fun writeBool(fieldNumber: Int, value: Boolean) {
            writeTag(fieldNumber, WIRE_VARINT)
            writeVarint(if (value) 1L else 0L)
        }

        fun writeInt32(fieldNumber: Int, value: Int) {
            writeTag(fieldNumber, WIRE_VARINT)
            writeVarint(value.toLong())
        }

        fun writeDouble(fieldNumber: Int, value: Double) {
            writeTag(fieldNumber, WIRE_64BIT)
            val buf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            buf.putDouble(value)
            out.write(buf.array())
        }

        fun writeMessage(fieldNumber: Int, block: Writer.() -> Unit) {
            val nested = Writer()
            nested.block()
            writeBytes(fieldNumber, nested.toByteArray())
        }

        fun toByteArray(): ByteArray = out.toByteArray()
    }

    class Reader(private val data: ByteArray) {
        private var pos = 0

        fun hasMore(): Boolean = pos < data.size

        private fun readByte(): Int {
            if (pos >= data.size) throw IllegalArgumentException("Unexpected end of protobuf stream")
            return data[pos++].toInt() and 0xFF
        }

        fun readVarint(): Long {
            var result = 0L
            var shift = 0
            while (shift < 64) {
                val b = readByte()
                result = result or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) return result
                shift += 7
            }
            throw IllegalArgumentException("Malformed protobuf varint")
        }

        fun readTag(): Pair<Int, Int> {
            val tag = readVarint().toInt()
            return (tag ushr 3) to (tag and 0x07)
        }

        fun readBytes(): ByteArray {
            val len = readVarint().toInt()
            if (len < 0 || pos + len > data.size) {
                throw IllegalArgumentException("Invalid protobuf length: $len")
            }
            val slice = data.copyOfRange(pos, pos + len)
            pos += len
            return slice
        }

        fun readString(): String = String(readBytes(), StandardCharsets.UTF_8)

        fun readDouble(): Double {
            if (pos + 8 > data.size) throw IllegalArgumentException("Invalid protobuf double")
            val value = ByteBuffer.wrap(data, pos, 8).order(ByteOrder.LITTLE_ENDIAN).double
            pos += 8
            return value
        }

        fun skipField(wireType: Int) {
            when (wireType) {
                WIRE_VARINT -> readVarint()
                WIRE_64BIT -> {
                    if (pos + 8 > data.size) throw IllegalArgumentException("Truncated 64-bit field")
                    pos += 8
                }
                WIRE_LENGTH_DELIMITED -> {
                    val len = readVarint().toInt()
                    if (len < 0 || pos + len > data.size) throw IllegalArgumentException("Truncated bytes")
                    pos += len
                }
                WIRE_32BIT -> {
                    if (pos + 4 > data.size) throw IllegalArgumentException("Truncated 32-bit field")
                    pos += 4
                }
                else -> throw IllegalArgumentException("Unsupported protobuf wire type: $wireType")
            }
        }
    }

    data class TranslationResponseProto(
        val url: String = "",
        val duration: Double = 0.0,
        val status: Int = 0,
        val remainingTime: Int = -1,
        val code: String = "",
        val language: String = "",
        val message: String = "",
        val isLivelyVoiceAllowed: Boolean = false,
        val shouldSendFailedRequest: Boolean = false
    )

    data class SessionResponseProto(
        val secretKey: String = "",
        val expires: Int = 0
    )

    data class SubtitleItemProto(
        val language: String = "",
        val url: String = "",
        val translatedLanguage: String = "",
        val translatedUrl: String = ""
    )

    data class SubtitlesResponseProto(
        val waiting: Boolean = false,
        val subtitles: List<SubtitleItemProto> = emptyList()
    )

    fun encodeSessionRequest(uuid: String, module: String = "video-translation"): ByteArray =
        Writer().apply {
            writeString(1, uuid)
            writeString(2, module)
        }.toByteArray()

    fun decodeSessionResponse(bytes: ByteArray): SessionResponseProto {
        var secretKey = ""
        var expires = 0
        val reader = Reader(bytes)
        while (reader.hasMore()) {
            val (field, wire) = reader.readTag()
            when (field) {
                1 -> if (wire == WIRE_LENGTH_DELIMITED) secretKey = reader.readString() else reader.skipField(wire)
                2 -> if (wire == WIRE_VARINT) expires = reader.readVarint().toInt() else reader.skipField(wire)
                else -> reader.skipField(wire)
            }
        }
        return SessionResponseProto(secretKey = secretKey, expires = expires)
    }

    fun encodeTranslationRequest(
        url: String,
        firstRequest: Boolean,
        durationSeconds: Double,
        sourceLanguage: String,
        responseLanguage: String,
        forceSourceLang: Boolean,
        bypassCache: Boolean,
        useLivelyVoice: Boolean,
        videoTitle: String
    ): ByteArray = Writer().apply {
        writeString(3, url)
        writeBool(5, firstRequest)
        writeDouble(6, if (durationSeconds > 1.0) durationSeconds else 310.0)
        writeInt32(7, 1)
        if (sourceLanguage.isNotBlank()) {
            writeString(8, sourceLanguage)
        }
        writeBool(9, forceSourceLang && sourceLanguage.isNotBlank())
        writeInt32(10, 0)
        writeString(14, responseLanguage.ifBlank { "ru" })
        writeInt32(15, 1)
        writeInt32(16, 2)
        if (bypassCache) {
            writeBool(17, true)
        }
        if (useLivelyVoice) {
            writeBool(18, true)
        }
        if (videoTitle.isNotBlank()) {
            writeString(19, videoTitle)
        }
    }.toByteArray()

    fun decodeTranslationResponse(bytes: ByteArray): TranslationResponseProto {
        var url = ""
        var duration = 0.0
        var status = 0
        var remainingTime = -1
        var code = ""
        var language = ""
        var message = ""
        var isLivelyAllowed = false
        var shouldSendFailed = false

        val reader = Reader(bytes)
        while (reader.hasMore()) {
            val (field, wire) = reader.readTag()
            when (field) {
                1 -> if (wire == WIRE_LENGTH_DELIMITED) url = reader.readString() else reader.skipField(wire)
                2 -> if (wire == WIRE_64BIT) duration = reader.readDouble() else reader.skipField(wire)
                4 -> if (wire == WIRE_VARINT) status = reader.readVarint().toInt() else reader.skipField(wire)
                5 -> if (wire == WIRE_VARINT) remainingTime = reader.readVarint().toInt() else reader.skipField(wire)
                7 -> if (wire == WIRE_LENGTH_DELIMITED) code = reader.readString() else reader.skipField(wire)
                8 -> if (wire == WIRE_LENGTH_DELIMITED) language = reader.readString() else reader.skipField(wire)
                9 -> if (wire == WIRE_LENGTH_DELIMITED) message = reader.readString() else reader.skipField(wire)
                10 -> if (wire == WIRE_VARINT) isLivelyAllowed = reader.readVarint() != 0L else reader.skipField(wire)
                11 -> if (wire == WIRE_VARINT) shouldSendFailed = reader.readVarint() != 0L else reader.skipField(wire)
                else -> reader.skipField(wire)
            }
        }
        return TranslationResponseProto(
            url = url,
            duration = duration,
            status = status,
            remainingTime = remainingTime,
            code = code,
            language = language,
            message = message,
            isLivelyVoiceAllowed = isLivelyAllowed,
            shouldSendFailedRequest = shouldSendFailed
        )
    }

    fun encodeSubtitlesRequest(url: String, language: String): ByteArray =
        Writer().apply {
            writeString(1, url)
            if (language.isNotBlank()) writeString(2, language)
        }.toByteArray()

    fun decodeSubtitlesResponse(bytes: ByteArray): SubtitlesResponseProto {
        var waiting = false
        val items = mutableListOf<SubtitleItemProto>()
        val reader = Reader(bytes)
        while (reader.hasMore()) {
            val (field, wire) = reader.readTag()
            when (field) {
                1 -> if (wire == WIRE_VARINT) waiting = reader.readVarint() != 0L else reader.skipField(wire)
                2 -> if (wire == WIRE_LENGTH_DELIMITED) {
                    items += decodeSubtitleItem(reader.readBytes())
                } else reader.skipField(wire)
                else -> reader.skipField(wire)
            }
        }
        return SubtitlesResponseProto(waiting = waiting, subtitles = items)
    }

    private fun decodeSubtitleItem(bytes: ByteArray): SubtitleItemProto {
        var language = ""
        var url = ""
        var translatedLanguage = ""
        var translatedUrl = ""
        val reader = Reader(bytes)
        while (reader.hasMore()) {
            val (field, wire) = reader.readTag()
            when (field) {
                1 -> if (wire == WIRE_LENGTH_DELIMITED) language = reader.readString() else reader.skipField(wire)
                2 -> if (wire == WIRE_LENGTH_DELIMITED) url = reader.readString() else reader.skipField(wire)
                4 -> if (wire == WIRE_LENGTH_DELIMITED) translatedLanguage = reader.readString() else reader.skipField(wire)
                5 -> if (wire == WIRE_LENGTH_DELIMITED) translatedUrl = reader.readString() else reader.skipField(wire)
                else -> reader.skipField(wire)
            }
        }
        return SubtitleItemProto(
            language = language,
            url = url,
            translatedLanguage = translatedLanguage,
            translatedUrl = translatedUrl
        )
    }
}
