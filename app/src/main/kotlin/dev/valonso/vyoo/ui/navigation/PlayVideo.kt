package dev.valonso.vyoo.ui.navigation

import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.model.WatchStatusValue
import dev.valonso.vyoo.data.model.isOngoing

/** Plays a video, from the download [offlineDownloadId] if it is given. */
typealias PlayVideo = (videoSlug: String, startFromBeginning: Boolean, offlineDownloadId: Long?) -> Unit

/** Plays the entry where the user left it or, when it has no video, opens its show. */
internal fun Entry.playOrOpen(play: PlayVideo, openShow: (ShowKind, String) -> Unit) {
    val videoSlug = playableVideoSlug()
    if (videoSlug != null) play(videoSlug, false, null) else show?.let { openShow(it.kind, it.slug) }
}

/** Plays the title, or its next episode, where the user left it. When there is no video, opens its page. */
internal fun Show.playOrOpen(play: PlayVideo, openShow: (ShowKind, String) -> Unit) {
    val videoSlug = playableVideoSlug()
    if (videoSlug != null) play(videoSlug, false, null) else openShow(kind, slug)
}

/** Whether a movie was left halfway: neither barely started nor nearly finished. */
internal val Show.isMovieInProgress: Boolean get() = isMovie && isOngoing(watchStatus?.percent)

/** How far into the video that [playOrOpen] plays the user is, from 0 to 1, if they left it halfway. */
internal fun Show.resumeFraction(): Float? = when {
    isMovieInProgress -> ((watchStatus?.percent ?: 0.0) / 100).toFloat()
    isSerie -> nextEntry?.progress?.takeIf { it.isOngoing }?.progressFraction
    else -> null
}

/** What the button that plays a title says. */
internal fun Show.playLabel(): String = when {
    isSerie && nextEntry != null -> nextEntry.displayCode()?.let { if (nextEntry.isOngoing) "Resume $it" else "Play $it" } ?: "Resume"
    firstShow != null -> "Play ${firstShow.name}"
    isMovieInProgress || isSerie && watchStatus?.status == WatchStatusValue.WATCHING -> "Resume"
    else -> "Play"
}
