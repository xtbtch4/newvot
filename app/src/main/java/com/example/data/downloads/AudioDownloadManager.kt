package com.example.data.downloads

import android.content.Context
import com.example.data.model.DownloadedAudio
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

/**
 * Downloads translated VOT MP3 audio tracks to app-private offline storage
 * so users can replay or keep voice-overs in the Downloads tab.
 */
class AudioDownloadManager(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    private val downloadsDir: File
        get() = File(context.filesDir, "vot_downloads").apply {
            if (!exists()) mkdirs()
        }

    suspend fun downloadAudio(
        videoId: String,
        title: String,
        channelName: String,
        thumbnailUrl: String,
        language: String,
        audioUrl: String,
        isLivelyVoice: Boolean
    ): Result<DownloadedAudio> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = "${videoId}_${language.lowercase()}.mp3"
            val destFile = File(downloadsDir, safeName)
            val tmpFile = File(downloadsDir, "$safeName.part")

            val req = Request.Builder().url(audioUrl).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Пустой ответ")
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }
            }

            if (destFile.exists()) destFile.delete()
            if (!tmpFile.renameTo(destFile)) {
                tmpFile.copyTo(destFile, overwrite = true)
                tmpFile.delete()
            }

            DownloadedAudio(
                videoId = videoId,
                title = title,
                channelName = channelName,
                thumbnailUrl = thumbnailUrl,
                language = language.uppercase(),
                localPath = destFile.absolutePath,
                sizeBytes = destFile.length(),
                isLivelyVoice = isLivelyVoice
            )
        }
    }

    fun deleteFile(localPath: String) {
        runCatching {
            val file = File(localPath)
            if (file.exists()) file.delete()
        }
    }
}
