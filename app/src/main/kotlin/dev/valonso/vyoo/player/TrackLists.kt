package dev.valonso.vyoo.player

import android.content.res.Resources
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Tracks
import dev.valonso.vyoo.R
import dev.valonso.vyoo.util.LanguageMatcher

internal fun Tracks.audioTracks(resources: Resources): List<SelectableTrack> =
    selectable(C.TRACK_TYPE_AUDIO) { format, position -> format.audioLabel(resources) ?: resources.getString(R.string.audio_number, position) }

internal fun Tracks.subtitleTracks(resources: Resources): List<SelectableTrack> =
    selectable(C.TRACK_TYPE_TEXT) { format, position -> format.subtitleLabel(resources) ?: resources.getString(R.string.subtitle_number, position) }

internal fun Tracks.formatOf(track: SelectableTrack): Format? =
    groups.getOrNull(track.groupIndex)?.takeIf { track.trackIndex < it.length }?.getTrackFormat(track.trackIndex)

private fun Tracks.selectable(type: Int, label: (Format, position: Int) -> String): List<SelectableTrack> = buildList {
    groups.forEachIndexed { groupIndex, group ->
        if (group.type != type) return@forEachIndexed
        for (trackIndex in 0 until group.length) {
            val format = group.getTrackFormat(trackIndex)
            add(
                SelectableTrack(
                    id = "$type-$groupIndex-$trackIndex-${format.id.orEmpty()}",
                    label = label(format, size + 1),
                    language = format.language,
                    isAss = format.isAss,
                    isSelected = group.isTrackSelected(trackIndex),
                    groupIndex = groupIndex,
                    trackIndex = trackIndex,
                ),
            )
        }
    }
}

private val Format.isAss: Boolean get() = sampleMimeType == MimeTypes.TEXT_SSA || codecs == MimeTypes.TEXT_SSA

private fun Format.audioLabel(resources: Resources): String? = labelOf {
    when (channelCount) {
        Format.NO_VALUE, 0 -> Unit
        1 -> add(resources.getString(R.string.mono))
        2 -> add(resources.getString(R.string.stereo))
        6 -> add("5.1")
        8 -> add("7.1")
        else -> add(resources.getQuantityString(R.plurals.channel_count, channelCount, channelCount))
    }
    sampleMimeType?.let { add(it.substringAfter('/').uppercase()) }
}

private fun Format.subtitleLabel(resources: Resources): String? = labelOf {
    if (selectionFlags and C.SELECTION_FLAG_FORCED != 0) add(resources.getString(R.string.forced))
    val format = when {
        isAss -> "ASS"
        sampleMimeType == MimeTypes.APPLICATION_SUBRIP -> "SRT"
        sampleMimeType == MimeTypes.TEXT_VTT -> "VTT"
        sampleMimeType == MimeTypes.APPLICATION_PGS -> "PGS"
        sampleMimeType == MimeTypes.APPLICATION_VOBSUB -> "VobSub"
        else -> null
    }
    if (format != null && !label.orEmpty().contains(format, ignoreCase = true)) add(format)
}

/** The track's own label, its language if the label doesn't say it, then [details]. Null if nothing is known. */
private fun Format.labelOf(details: MutableList<String>.() -> Unit): String? = buildList {
    label?.takeIf { it.isNotBlank() }?.let(::add)
    language?.let(LanguageMatcher::displayName)
        ?.takeUnless { label.orEmpty().contains(it, ignoreCase = true) }
        ?.let(::add)
    details()
}.joinToString("  ").ifEmpty { null }

/**
 * The track of [tracks] that best matches what was picked before: its [language], regional variant
 * first, and among those its [label] or, on the same video, its id. ASS wins between equals.
 */
internal fun preferredTrack(
    tracks: List<SelectableTrack>,
    language: String?,
    label: String?,
    sameVideoTrackId: String? = null,
    trackLabel: (SelectableTrack) -> String?,
): SelectableTrack? {
    val tag = LanguageMatcher.canonicalTag(language)
    val matchingLanguage = tracks.filter { LanguageMatcher.matches(it.language, language) }
    val (exactLanguage, otherVariants) = matchingLanguage.partition { LanguageMatcher.canonicalTag(it.language) == tag }
    if (!label.isNullOrBlank()) {
        val candidates = if (tag == null) tracks else exactLanguage + otherVariants
        val sameLabel = candidates.filter { label.equals(trackLabel(it), ignoreCase = true) }
        (sameLabel.find { it.id == sameVideoTrackId } ?: sameLabel.firstOrNull())?.let { return it }
    }
    val candidates = exactLanguage.ifEmpty { otherVariants }
    return (if (tag == null) tracks else candidates).find { it.id == sameVideoTrackId }
        ?: candidates.find { it.isAss }
        ?: candidates.firstOrNull()
}
