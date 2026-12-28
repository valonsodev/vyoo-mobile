package dev.valonso.vyoo.ui.downloads

import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.util.formatBytes

/** The downloads as phones list them. */
internal data class DownloadGroups(
    /** Not on the device yet: queued, running or failed. */
    val pending: List<DownloadEntity>,
    val finished: List<DownloadedTitle>,
)

/** A movie, or the episodes there are of a series in the order they are watched. */
internal data class DownloadedTitle(val downloads: List<DownloadEntity>) {
    private val first: DownloadEntity get() = downloads.first()
    val key: String get() = "${first.serverId}:${first.showSlug}"
    val name: String get() = first.showName
    val isSeries: Boolean get() = downloads.any { it.isEpisode }
    val totalBytes: Long get() = downloads.sumOf { it.totalBytes }
    fun countLabel(): String = downloads.size.let { if (it == 1) "1 episode" else "$it episodes" }

    val hasSeveralSeasons: Boolean get() = downloads.distinctBy { it.seasonNumber }.size > 1
}

/** [downloads] come newest first, and so do the titles. */
internal fun groupDownloads(downloads: List<DownloadEntity>): DownloadGroups {
    val (finished, pending) = downloads.partition { it.isCompleted }
    return DownloadGroups(
        // The one that was asked for first is the one that comes first.
        pending = pending.sortedBy { it.createdAt },
        finished = finished
            .groupBy { it.serverId to it.showSlug }
            .map { (_, ofTitle) ->
                DownloadedTitle(
                    // Specials, which have no season or are in 0, go last.
                    ofTitle.sortedWith(
                        compareBy(
                            { it.seasonNumber?.takeIf { season -> season > 0 } ?: Int.MAX_VALUE },
                            { it.episodeNumber ?: Int.MAX_VALUE },
                            { it.createdAt },
                        ),
                    ),
                )
            },
    )
}

/** Movies are kept under their own name, episodes under one of theirs. */
internal val DownloadEntity.isEpisode: Boolean get() = seasonNumber != null || episodeNumber != null || title != showName

/** Whether it was watched or how much is left of it, and its size. */
internal fun DownloadEntity.finishedDetail(): String =
    listOfNotNull(watchedLabel(), formatBytes(totalBytes)).joinToString(", ")
