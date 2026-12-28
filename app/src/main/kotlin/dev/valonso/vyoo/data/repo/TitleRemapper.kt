package dev.valonso.vyoo.data.repo

import dev.valonso.vyoo.data.api.AdminApi
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.EntryKind
import dev.valonso.vyoo.data.model.LibraryTitle
import dev.valonso.vyoo.data.model.LinkTarget
import dev.valonso.vyoo.data.model.MetadataMatch
import dev.valonso.vyoo.data.model.ScanStatus
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** How the files of [from] move to [to], the title it should have been. */
data class RemapPlan(
    val from: Show,
    val to: LibraryTitle,
    /** Where each file goes, by its id. */
    val links: Map<String, List<LinkTarget>> = emptyMap(),
    /** The paths of files with an episode that [to] doesn't have. They lose that link. */
    val misfits: List<String> = emptyList(),
) {
    /** The server turned [from] itself into the new title, which happens when they share name and year. */
    val isInPlace: Boolean get() = from.id == to.id
}

/**
 * Replaces a title that was matched wrong with the right one. The server has no request for it: the
 * right title is added, the files are linked to it, and only then is the wrong one deleted. Stopping
 * or failing at any point before that leaves the old title as it was.
 */
@Inject
class TitleRemapper(private val admin: AdminApi, private val catalog: CatalogApi) {

    /** Adds [match] to the library if it isn't there, however long the scanner takes, and plans the move. */
    suspend fun plan(show: Show, match: MetadataMatch): RemapPlan {
        val existing = find(show, match)
        check(existing?.id != show.id) { "${show.name} is already matched to this title." }
        val target = existing ?: add(show, match)
        return when {
            target.id == show.id -> RemapPlan(show, target)
            show.kind == ShowKind.MOVIE -> planMovie(show, target)
            else -> planSerie(show, target)
        }
    }

    /** Moves the files and deletes the old title. Once started, it isn't left halfway. */
    suspend fun apply(plan: RemapPlan) {
        if (plan.isInPlace) return
        withContext(NonCancellable) {
            if (plan.links.isNotEmpty()) {
                val linked = admin.addLinks(plan.links).filter { it.entries.isNotEmpty() }.mapTo(HashSet()) { it.id }
                check(linked.containsAll(plan.links.keys)) {
                    "Kyoo didn't link every file to ${plan.to.name}, so ${plan.from.name} was kept."
                }
            }
            admin.deleteShow(plan.from)
        }
    }

    private suspend fun find(show: Show, match: MetadataMatch): LibraryTitle? =
        (listOf(admin.libraryTitle(show)) + admin.libraryTitles(show.kind, match.name)).find { it.isSameAs(match) }

    private suspend fun add(show: Show, match: MetadataMatch): LibraryTitle {
        val request = admin.addFromProvider(show.kind, match)
        while (true) {
            delay(POLL_INTERVAL_MS)
            // A request that is done is no longer listed.
            val scan = admin.scanStatus().find { it.id == request.id } ?: break
            check(scan.status != ScanStatus.FAILED) {
                listOfNotNull("Kyoo couldn't add ${match.name}.", scan.error?.message).joinToString(" ")
            }
        }
        return checkNotNull(find(show, match)) { "Kyoo added ${match.name}, but it can't be found in the library." }
    }

    private suspend fun planMovie(show: Show, target: LibraryTitle): RemapPlan {
        val files = catalog.show(show.kind, show.slug).videos.orEmpty()
        return RemapPlan(show, target, links = files.associate { it.id to listOf(LinkTarget.Movie(target.slug)) })
    }

    private suspend fun planSerie(show: Show, target: LibraryTitle): RemapPlan {
        val bySamePlace = catalog.allEntries(target.slug).associateBy { it.place() }
        val links = mutableMapOf<String, List<LinkTarget>>()
        val misfits = mutableListOf<String>()
        for (file in admin.serieVideos(show.slug)) {
            // The server also lists loose files of the same name. They stay unmatched.
            if (file.entries.isEmpty()) continue
            val targets = file.entries.mapNotNull { bySamePlace[it.place()] }.map { LinkTarget.Entry(it.slug) }
            if (targets.isNotEmpty()) links[file.id] = targets
            if (targets.size < file.entries.size) misfits += file.path ?: file.id
        }
        return RemapPlan(show, target, links, misfits)
    }

    /** What tells an entry apart within its series, and so finds the same one in another. */
    private fun Entry.place(): List<Any?> = when (kind) {
        EntryKind.EPISODE -> listOf(kind, seasonNumber, episodeNumber)
        EntryKind.SPECIAL -> listOf(kind, number)
        EntryKind.MOVIE -> listOf(kind, name?.lowercase() ?: slug)
    }

    private companion object {
        const val POLL_INTERVAL_MS = 2_000L
    }
}
