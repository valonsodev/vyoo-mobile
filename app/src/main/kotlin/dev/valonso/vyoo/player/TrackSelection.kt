package dev.valonso.vyoo.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import dev.valonso.vyoo.data.db.ShowTrackPrefEntity
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.data.prefs.LanguagePreference

/** Tells the player which audio, subtitle and video tracks to play. */
@OptIn(UnstableApi::class)
internal class TrackSelection(private val context: Context) {
    val selector = DefaultTrackSelector(context)

    val subtitlesDisabled: Boolean get() = C.TRACK_TYPE_TEXT in selector.parameters.disabledTrackTypes

    /** Forgets what was picked for the last video, leaving the languages in [settings] to choose. */
    fun reset(settings: AppSettings) = edit {
        clearOverridesOfType(C.TRACK_TYPE_AUDIO)
        clearOverridesOfType(C.TRACK_TYPE_TEXT)
        setTrackTypeDisabled(C.TRACK_TYPE_TEXT, settings.preferredSubtitleLanguage == LanguagePreference.OFF)
        setPreferredAudioLanguage(settings.preferredAudioLanguage.ifCode())
        setPreferredTextLanguage(settings.preferredSubtitleLanguage.ifCode())
    }

    /** Keeps HLS from picking a variant taller than [maxHeight]. */
    fun limitHeight(maxHeight: Int?) = edit {
        if (maxHeight == null) clearVideoSizeConstraints() else setMaxVideoSize(Int.MAX_VALUE, maxHeight)
    }

    fun selectAudio(tracks: Tracks, track: SelectableTrack) = edit { override(tracks, track) }

    /** Selects a subtitle track, or turns subtitles off for null. */
    fun selectSubtitles(tracks: Tracks, track: SelectableTrack?) = edit {
        setTrackTypeDisabled(C.TRACK_TYPE_TEXT, track == null)
        if (track == null) clearOverridesOfType(C.TRACK_TYPE_TEXT) else override(tracks, track)
    }

    /**
     * Picks the audio in [tracks] the user last picked for this show or, without that, the one the
     * settings ask for. [sameVideoTrackId] is the track picked on this very video, if it was.
     */
    fun applyPreferredAudio(
        tracks: Tracks,
        remembered: ShowTrackPrefEntity?,
        sameVideoTrackId: String?,
        settings: AppSettings,
        originalLanguage: String?,
    ) {
        val hasRemembered = remembered?.preferredAudioLanguage != null || remembered?.preferredAudioLabel != null
        val language = when {
            hasRemembered || sameVideoTrackId != null -> remembered?.preferredAudioLanguage
            settings.preferredAudioLanguage == LanguagePreference.ORIGINAL -> originalLanguage
            else -> settings.preferredAudioLanguage.ifCode()
        }
        preferredTrack(tracks.audioTracks(context.resources), language, remembered?.preferredAudioLabel, sameVideoTrackId) {
            tracks.formatOf(it)?.label
        }?.let { selectAudio(tracks, it) }
    }

    /** Like [applyPreferredAudio], for subtitles. */
    fun applyPreferredSubtitles(tracks: Tracks, remembered: ShowTrackPrefEntity?, settings: AppSettings) {
        if (remembered?.subtitlesDisabled ?: (settings.preferredSubtitleLanguage == LanguagePreference.OFF)) {
            selectSubtitles(tracks, null)
            return
        }
        val hasRemembered = remembered?.preferredSubtitleLanguage != null || remembered?.preferredSubtitleLabel != null
        val language =
            if (hasRemembered) remembered.preferredSubtitleLanguage else settings.preferredSubtitleLanguage.ifCode()
        val track = preferredTrack(tracks.subtitleTracks(context.resources), language, remembered?.preferredSubtitleLabel) {
            tracks.formatOf(it)?.label
        }
        // Without a match, the player goes by the default and forced flags in the file.
        if (track != null) selectSubtitles(tracks, track) else edit { setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false) }
    }

    private fun TrackSelectionParameters.Builder.override(tracks: Tracks, track: SelectableTrack) {
        val group = tracks.groups.getOrNull(track.groupIndex) ?: return
        setTrackTypeDisabled(group.type, false)
        setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, track.trackIndex))
    }

    private inline fun edit(changes: TrackSelectionParameters.Builder.() -> Unit) {
        selector.parameters = selector.buildUponParameters().apply(changes).build()
    }

    /** This language setting as a language code, or null if it is one of the special values. */
    private fun String.ifCode(): String? = takeUnless {
        it == LanguagePreference.DEFAULT || it == LanguagePreference.ORIGINAL || it == LanguagePreference.OFF
    }
}
