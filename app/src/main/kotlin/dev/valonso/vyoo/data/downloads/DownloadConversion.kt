package dev.valonso.vyoo.data.downloads

import dev.valonso.vyoo.data.model.VideoInfo
import dev.valonso.vyoo.data.prefs.DownloadQuality
import java.util.Base64

/** The transcoder's download route for a file: its path in unpadded base64url, as the web app sends it. */
internal fun transcodeDownloadPath(videoPath: String, quality: DownloadQuality): String {
    val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(videoPath.toByteArray())
    return "/video/$encoded/download/${quality.apiValue}"
}

/**
 * [requested], unless the video can't be converted (no path known) or is no taller than the quality
 * asked, in which case the original file is smaller or the same.
 */
internal fun effectiveQuality(requested: DownloadQuality, info: VideoInfo?): DownloadQuality {
    val targetHeight = requested.height
    if (targetHeight == null || info?.path.isNullOrBlank()) return DownloadQuality.ORIGINAL
    val source = info.videos.firstOrNull { it.isDefault } ?: info.videos.firstOrNull()
    val sourceHeight = source?.height
    return if (sourceHeight != null && sourceHeight <= targetHeight) DownloadQuality.ORIGINAL else requested
}
