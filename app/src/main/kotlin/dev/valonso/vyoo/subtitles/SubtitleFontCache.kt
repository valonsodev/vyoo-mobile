package dev.valonso.vyoo.subtitles

import android.content.Context
import android.net.Uri
import dev.valonso.vyoo.data.api.VideoApi
import dev.valonso.vyoo.data.downloads.totalSize
import dev.valonso.vyoo.util.mapConcurrently
import dev.valonso.vyoo.util.runSuspendCatching
import dev.zacsweers.metro.Inject
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber

/** Fonts Kyoo extracted from videos, for the ASS subtitles it serves outside of them. */
@Inject
class SubtitleFontCache(context: Context, private val videos: VideoApi) {
    private val directory = File(context.cacheDir, "vyoo_fonts")

    /** The fonts at [links], by name, downloading the ones not cached. Those that can't be had are left out. */
    suspend fun load(links: List<String>): List<Pair<String, ByteArray>> = withContext(Dispatchers.IO) {
        directory.mkdirs()
        // Playback waits for these, so they are fetched together, but not so many as to flood the server.
        // distinct() keeps two coroutines from writing the same file.
        links.distinct().mapConcurrently(PARALLELISM) { link ->
            runSuspendCatching { Uri.decode(link.substringAfterLast('/')).ifBlank { "font.ttf" } to load(link) }
                .onFailure { Timber.w(it, "Failed to load font %s", link) }
                .getOrNull()
        }.filterNotNull()
    }

    private suspend fun load(link: String): ByteArray {
        val cached = File(directory, sha1(link))
        if (cached.length() > 0L) return cached.readBytes()
        return videos.bytes(link, maxBytes = MAX_FONT_BYTES).also { bytes ->
            // Renamed into place, so an interrupted write can't leave half a font behind.
            val temporary = File(directory, "${cached.name}.tmp")
            temporary.writeBytes(bytes)
            temporary.renameTo(cached)
        }
    }

    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) { directory.totalSize() }

    suspend fun clear() = withContext(Dispatchers.IO) { directory.deleteRecursively() }

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val PARALLELISM = 4
        const val MAX_FONT_BYTES = 16L * 1024 * 1024
    }
}
