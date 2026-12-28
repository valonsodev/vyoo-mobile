package dev.valonso.vyoo.player

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.valonso.vyoo.data.api.VideoApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

/** One preview frame: the part of a sprite sheet that shows the video from [startMs] to [endMs]. */
data class ThumbnailCue(
    val startMs: Long,
    val endMs: Long,
    val url: String,
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

object ThumbnailVtt {
    /**
     * Parses Kyoo's `thumbnails.vtt`: cues of `00:00:00.000 --> 00:00:10.000` followed by
     * `/video/<path>/thumbnails.jpg#xywh=x,y,w,h`. Malformed cues are skipped.
     */
    fun parse(text: String): List<ThumbnailCue> {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val cues = mutableListOf<ThumbnailCue>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val arrow = line.indexOf("-->")
            if (arrow < 0 || i + 1 >= lines.size) {
                i++
                continue
            }
            val start = parseTime(line.substring(0, arrow))
            val end = parseTime(line.substring(arrow + 3))
            val target = lines[i + 1]
            val hash = target.indexOf("#xywh=")
            val box = if (hash >= 0) target.substring(hash + 6).split(',').mapNotNull { it.trim().toIntOrNull() } else emptyList()
            if (start != null && end != null && box.size == 4 && box[2] > 0 && box[3] > 0) {
                cues += ThumbnailCue(start, end, target.substring(0, hash), box[0], box[1], box[2], box[3])
            }
            i += 2
        }
        return cues.sortedBy { it.startMs }
    }

    /** `HH:MM:SS.mmm` or `MM:SS.mmm` in milliseconds. */
    private fun parseTime(raw: String): Long? {
        val parts = raw.trim().split(':')
        if (parts.size !in 2..3) return null
        val seconds = parts.last().toDoubleOrNull() ?: return null
        val minutes = parts[parts.size - 2].toLongOrNull() ?: return null
        val hours = if (parts.size == 3) parts[0].toLongOrNull() ?: return null else 0L
        return (hours * 3_600_000L) + (minutes * 60_000L) + (seconds * 1000.0).toLong()
    }
}

/**
 * Preview frames for a video's seek bar. The sprite sheets stay compressed in memory and only the
 * frames asked for are decoded, through [BitmapRegionDecoder], so a sheet of 300 frames costs its
 * JPEG size (a few MB) instead of tens of MB of pixels.
 */
class SeekThumbnails private constructor(
    val cues: List<ThumbnailCue>,
    private val decoders: Map<String, BitmapRegionDecoder>,
) {
    private val lock = Mutex()
    private val cache = LruCache<Int, ImageBitmap>(48)
    private var closed = false

    /** Aspect ratio (width / height) of the frames. */
    val aspectRatio: Float = cues.first().let { it.width.toFloat() / it.height.toFloat() }

    /** The cue showing [positionMs]. */
    fun indexAt(positionMs: Long): Int {
        var low = 0
        var high = cues.lastIndex
        while (low < high) {
            val mid = (low + high + 1) ushr 1
            if (cues[mid].startMs <= positionMs) low = mid else high = mid - 1
        }
        return low
    }

    /** Decodes the frame of cue [index], off the main thread; null once closed or on failure. */
    suspend fun frame(index: Int): ImageBitmap? {
        cache.get(index)?.let { return it }
        return withContext(Dispatchers.Default) {
            lock.withLock {
                if (closed) return@withLock null
                cache.get(index)?.let { return@withLock it }
                val cue = cues.getOrNull(index) ?: return@withLock null
                val decoder = decoders[cue.url] ?: return@withLock null
                val rect = Rect(cue.x, cue.y, cue.x + cue.width, cue.y + cue.height)
                if (!rect.intersect(0, 0, decoder.width, decoder.height)) return@withLock null
                val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
                runCatching { decoder.decodeRegion(rect, options)?.asImageBitmap() }
                    .onFailure { Timber.w(it, "Failed to decode seek thumbnail %d", index) }
                    .getOrNull()
                    ?.also { cache.put(index, it) }
            }
        }
    }

    /** Frees the decoders. Frames already handed out stay valid. */
    suspend fun close() = withContext(Dispatchers.Default) {
        lock.withLock {
            closed = true
            decoders.values.forEach { it.recycle() }
            cache.evictAll()
        }
    }

    companion object {
        private const val MAX_CUES_BYTES = 2L * 1024 * 1024
        private const val MAX_SPRITE_BYTES = 24L * 1024 * 1024

        /** Loads the previews Kyoo made for [videoSlug]; null when the server has none. */
        suspend fun load(videos: VideoApi, videoSlug: String): SeekThumbnails? {
            val vtt = videos.bytes(videos.thumbnailsPath(videoSlug), maxBytes = MAX_CUES_BYTES)
            val cues = ThumbnailVtt.parse(vtt.decodeToString())
            if (cues.isEmpty()) return null
            val decoders = mutableMapOf<String, BitmapRegionDecoder>()
            try {
                for (url in cues.map { it.url }.distinct()) {
                    val bytes = videos.bytes(url, maxBytes = MAX_SPRITE_BYTES)
                    decoders[url] = withContext(Dispatchers.Default) { newDecoder(bytes) }
                }
            } catch (e: Throwable) {
                decoders.values.forEach { it.recycle() }
                throw e
            }
            return SeekThumbnails(cues, decoders)
        }

        private fun newDecoder(bytes: ByteArray): BitmapRegionDecoder =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                BitmapRegionDecoder.newInstance(bytes, 0, bytes.size)
            } else {
                @Suppress("DEPRECATION")
                BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
            }
    }
}
