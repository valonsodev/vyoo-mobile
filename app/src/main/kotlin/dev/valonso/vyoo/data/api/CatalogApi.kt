package dev.valonso.vyoo.data.api

import dev.valonso.vyoo.data.api.HttpMethod.DELETE
import dev.valonso.vyoo.data.api.HttpMethod.POST
import dev.valonso.vyoo.data.api.KyooHttp.Companion.jsonBody
import dev.valonso.vyoo.data.api.KyooUrl.encodeSegment
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.Extra
import dev.valonso.vyoo.data.model.LibraryFilters
import dev.valonso.vyoo.data.model.LibraryKindFilter
import dev.valonso.vyoo.data.model.LibrarySort
import dev.valonso.vyoo.data.model.Page
import dev.valonso.vyoo.data.model.PersonRole
import dev.valonso.vyoo.data.model.Season
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.model.StaffMember
import dev.valonso.vyoo.data.model.StaffRole
import dev.valonso.vyoo.data.model.Studio
import dev.valonso.vyoo.data.model.WatchStatus
import dev.valonso.vyoo.data.model.WatchStatusValue
import dev.zacsweers.metro.Inject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Browsing the library, and what the signed-in user watches in it. Paged lists take the `next` link
 * of the page before, which wins over every other argument.
 */
@Inject
class CatalogApi(private val http: KyooHttp) {

    // --- lists ---

    suspend fun nextUp(limit: Int = 20): Page<Entry> = http.get("/api/profiles/me/nextup", "limit" to limit)

    suspend fun news(limit: Int = 20): Page<Entry> = http.get("/api/news", "limit" to limit)

    suspend fun history(next: String? = null): Page<Entry> =
        http.getPage(next, "/api/profiles/me/history", "limit" to 40)

    suspend fun watchlist(status: WatchStatusValue? = null, next: String? = null): Page<Show> = http.getPage(
        next,
        "/api/profiles/me/watchlist",
        "limit" to PAGE_SIZE,
        "filter" to status?.let { "watchStatus eq ${it.apiValue}" },
    )

    /** Titles matching [query] best first or, without one, the whole library by [sort]. */
    suspend fun shows(
        query: String? = null,
        sort: LibrarySort = LibrarySort.RECENTLY_ADDED,
        filters: LibraryFilters = LibraryFilters(),
        showCollectionItems: Boolean = false,
        limit: Int = PAGE_SIZE,
        next: String? = null,
    ): Page<Show> {
        val search = query?.trim()?.ifEmpty { null }
        return http.getPage(
            next,
            "/api/shows",
            "limit" to limit,
            "query" to search,
            "sort" to sort.apiValue.takeIf { search == null },
            "filter" to filters.toODataClauses(includeWatchStatus = http.session.isSignedIn)
                .joinToString(" and ").ifEmpty { null },
            "ignoreInCollection" to false.takeIf { showCollectionItems },
        )
    }

    suspend fun randomShow(): Show = http.get("/api/shows/random")

    // --- a title ---

    suspend fun show(kind: ShowKind, slug: String): Show = http.get(
        "/api/${kind.resource}/${encodeSegment(slug)}",
        "with" to when (kind) {
            ShowKind.MOVIE -> "videos,studios,collection"
            ShowKind.SERIE -> "firstEntry,nextEntry,studios,collection"
            ShowKind.COLLECTION -> "firstShow"
        },
    )

    suspend fun collectionShows(slug: String): List<Show> = http.getAll("/api/collections/${encodeSegment(slug)}/shows")

    suspend fun seasons(serieSlug: String): List<Season> = http.getAll("/api/series/${encodeSegment(serieSlug)}/seasons")

    suspend fun seasonEntries(serieSlug: String, seasonNumber: Int): List<Entry> =
        http.getAll("/api/series/${encodeSegment(serieSlug)}/entries", "filter" to "seasonNumber eq $seasonNumber")

    suspend fun allEntries(serieSlug: String): List<Entry> = http.getAll("/api/series/${encodeSegment(serieSlug)}/entries")

    /** The episode the user played last, if any. */
    suspend fun lastWatchedEntry(serieSlug: String): Entry? {
        if (!http.session.isSignedIn) return null
        val page: Page<Entry> = http.get(
            "/api/series/${encodeSegment(serieSlug)}/entries",
            "limit" to 1,
            "sort" to "-playedDate",
            "filter" to "kind ne movie",
        )
        return page.items.firstOrNull()?.takeIf { it.progress?.playedDate != null }
    }

    suspend fun extras(serieSlug: String): List<Extra> =
        http.getAll("/api/series/${encodeSegment(serieSlug)}/extras", "sort" to "name")

    suspend fun staff(kind: ShowKind, slug: String, limit: Int = 20): List<StaffRole> =
        http.get<Page<StaffRole>>("/api/${kind.resource}/${encodeSegment(slug)}/staff", "limit" to limit).items

    // --- people and studios ---

    suspend fun person(slug: String): StaffMember = http.get("/api/staff/${encodeSegment(slug)}")

    suspend fun personRoles(slug: String): List<PersonRole> =
        http.getAll("/api/staff/${encodeSegment(slug)}/roles", "sort" to "-airDate")

    suspend fun studio(slug: String): Studio = http.get("/api/studios/${encodeSegment(slug)}")

    suspend fun studioShows(
        slug: String,
        sort: LibrarySort = LibrarySort.RECENTLY_ADDED,
        kindFilter: LibraryKindFilter = LibraryKindFilter.ALL,
        next: String? = null,
    ): Page<Show> = http.getPage(
        next,
        "/api/studios/${encodeSegment(slug)}/shows",
        "limit" to PAGE_SIZE,
        "sort" to sort.apiValue,
        "filter" to kindFilter.apiFilter,
    )

    // --- watch state ---

    suspend fun setWatchStatus(kind: ShowKind, slug: String, status: WatchStatusValue): WatchStatus = http.send(
        POST,
        "/api/${kind.resource}/${encodeSegment(slug)}/watchstatus",
        jsonBody(buildJsonObject { put("status", status.apiValue) }),
    )

    suspend fun deleteWatchStatus(kind: ShowKind, slug: String) =
        http.send<Unit>(DELETE, "/api/${kind.resource}/${encodeSegment(slug)}/watchstatus")

    suspend fun markSeasonWatched(serieSlug: String, seasonNumber: Int) =
        http.send<Unit>(POST, "/api/series/${encodeSegment(serieSlug)}/seasons/$seasonNumber/history")

    private companion object {
        const val PAGE_SIZE = 60
    }
}
