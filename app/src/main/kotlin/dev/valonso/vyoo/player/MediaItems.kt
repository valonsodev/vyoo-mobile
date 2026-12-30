package dev.valonso.vyoo.player

import android.content.res.Resources
import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import dev.valonso.vyoo.data.db.DownloadSubtitleEntity
import dev.valonso.vyoo.data.model.SubtitleTrackInfo
import dev.valonso.vyoo.data.model.isAssOrSsa
import java.io.File

internal fun PlaybackItem.toMediaItem(
    resources: Resources,
    uri: Uri,
    subtitles: List<MediaItem.SubtitleConfiguration>,
    mimeType: String? = null,
): MediaItem = MediaItem.Builder()
    .setUri(uri)
    .setMimeType(mimeType)
    .setMediaMetadata(MediaMetadata.Builder().setTitle(title.resolve(resources)).setSubtitle(subtitle?.resolve(resources)).build())
    .setSubtitleConfigurations(subtitles)
    .build()

/** This track as a file served at [url]. */
internal fun SubtitleTrackInfo.toConfiguration(resources: Resources, id: String, url: String): MediaItem.SubtitleConfiguration =
    subtitleConfiguration(url.toUri(), id, displayLabel().resolve(resources), language, extension, codec, isDefault, isForced)

internal fun DownloadSubtitleEntity.toConfiguration(id: String): MediaItem.SubtitleConfiguration =
    subtitleConfiguration(Uri.fromFile(File(filePath)), id, label, language, extension, codec, isDefault, isForced)

private fun subtitleConfiguration(
    uri: Uri,
    id: String,
    label: String,
    language: String?,
    extension: String?,
    codec: String?,
    isDefault: Boolean,
    isForced: Boolean,
): MediaItem.SubtitleConfiguration = MediaItem.SubtitleConfiguration.Builder(uri)
    .setId(id)
    .setLabel(label)
    .setLanguage(language)
    .setMimeType(subtitleMimeType(extension?.lowercase(), codec?.lowercase()))
    .setSelectionFlags(
        (if (isDefault) C.SELECTION_FLAG_DEFAULT else 0) or (if (isForced) C.SELECTION_FLAG_FORCED else 0),
    )
    .build()

private fun subtitleMimeType(extension: String?, codec: String?): String = when {
    isAssOrSsa(extension) || isAssOrSsa(codec) -> MimeTypes.TEXT_SSA
    extension == "vtt" || codec == "webvtt" -> MimeTypes.TEXT_VTT
    extension == "sup" || codec == "hdmv_pgs_subtitle" -> MimeTypes.APPLICATION_PGS
    else -> MimeTypes.APPLICATION_SUBRIP
}
