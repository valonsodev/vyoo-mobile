package dev.valonso.vyoo.data.downloads

import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.KyooApiException
import dev.valonso.vyoo.data.api.KyooHttp
import dev.valonso.vyoo.data.api.KyooJson
import dev.valonso.vyoo.data.model.ConversionStatus
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.textOf
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import okhttp3.HttpUrl
import okhttp3.Response

/**
 * Downloads a large file to [target], keeping what it has in a `.part` file so a later attempt
 * resumes with Range. If-Range on the ETag the server gave restarts a file that changed since.
 */
internal class ResumableDownload(private val http: KyooHttp, private val target: File) {
    private val partFile = File(target.path + ".part")
    private val etagFile = File(target.path + ".part.etag")

    /**
     * Returns the size of the finished file. While the server is still converting it, it answers 202
     * with its progress: that goes to [onConverting], and the file is asked for again after a while.
     */
    suspend fun run(
        url: HttpUrl,
        onConverting: suspend (ConversionStatus) -> Unit,
        onProgress: suspend (downloaded: Long, total: Long) -> Unit,
    ): Long {
        while (true) {
            val existingBytes = partFile.length()
            val request = http.request(url) {
                if (existingBytes > 0L) {
                    header("Range", "bytes=$existingBytes-")
                    if (etagFile.isFile) etagFile.readText().takeIf { it.isNotBlank() }?.let { header("If-Range", it) }
                }
            }
            val retryAfterSeconds = http.read(request) { response ->
                when {
                    response.code == HTTP_ACCEPTED -> {
                        val status = response.conversionStatus()
                        onConverting(status)
                        (response.header("Retry-After")?.toIntOrNull() ?: status.retryAfter).coerceIn(1, 30)
                    }
                    response.code == HTTP_RANGE_NOT_SATISFIABLE && existingBytes > 0L -> {
                        // What we have doesn't fit the file the server has now: start over.
                        discardPart()
                        0
                    }
                    !response.isSuccessful -> throw response.failure()
                    else -> {
                        response.header("ETag")?.let(etagFile::writeText)
                        save(response, resumeFrom = if (response.code == HTTP_PARTIAL) existingBytes else 0L, onProgress)
                        null
                    }
                }
            } ?: break
            if (retryAfterSeconds > 0) delay(retryAfterSeconds * 1000L)
        }
        finish()
        return target.length().also { onProgress(it, it) }
    }

    private suspend fun save(response: Response, resumeFrom: Long, onProgress: suspend (Long, Long) -> Unit) {
        val contentLength = response.body.contentLength()
        val total = if (contentLength > 0L) resumeFrom + contentLength else 0L
        var downloaded = resumeFrom
        var lastReportNs = 0L
        response.body.byteStream().use { input ->
            FileOutputStream(partFile, resumeFrom > 0L).use { output ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    val now = System.nanoTime()
                    if (now - lastReportNs >= REPORT_INTERVAL_NS) {
                        lastReportNs = now
                        onProgress(downloaded, total)
                    }
                }
            }
        }
    }

    private fun finish() {
        target.delete()
        if (!partFile.renameTo(target)) {
            partFile.copyTo(target, overwrite = true)
            partFile.delete()
        }
        etagFile.delete()
    }

    private fun discardPart() {
        partFile.delete()
        etagFile.delete()
    }

    private fun Response.conversionStatus(): ConversionStatus =
        runCatching { KyooJson.decodeFromString<ConversionStatus>(body.string()) }.getOrDefault(ConversionStatus())

    /** The converter explains its failures in JSON; the last line of its log says what went wrong. */
    private fun Response.failure(): IOException {
        val isConversion = code == HTTP_SERVER_ERROR && header("Content-Type").orEmpty().contains("json")
        val message = if (isConversion) {
            conversionStatus().error?.lineSequence()?.lastOrNull { it.isNotBlank() }?.asText() ?: textOf(R.string.the_server_couldnt_convert_the_video)
        } else {
            textOf(R.string.http_while_downloading_video, code)
        }
        return KyooApiException(code, message)
    }

    private companion object {
        const val HTTP_ACCEPTED = 202
        const val HTTP_PARTIAL = 206
        const val HTTP_RANGE_NOT_SATISFIABLE = 416
        const val HTTP_SERVER_ERROR = 500
        const val BUFFER_BYTES = 64 * 1024
        const val REPORT_INTERVAL_NS = 500_000_000L
    }
}
