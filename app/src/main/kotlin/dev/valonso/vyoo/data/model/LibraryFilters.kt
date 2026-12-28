package dev.valonso.vyoo.data.model

import java.util.Locale

enum class LibrarySort(val apiValue: String, val label: String) {
    RECENTLY_ADDED("-createdAt", "Recently added"),
    NAME_ASC("name", "Name (A–Z)"),
    NAME_DESC("-name", "Name (Z–A)"),
    NEWEST("-airDate", "Release date"),
    TOP_RATED("-rating:themoviedatabase", "Top rated"),
}

enum class LibraryKindFilter(val apiFilter: String?, val label: String) {
    ALL(null, "All"),
    MOVIES("kind eq movie", "Movies"),
    SERIES("kind eq serie", "Series"),
    COLLECTIONS("kind eq collection", "Collections"),
}

/** Shared filter set for both Library browsing and Search results. */
data class LibraryFilters(
    val kindFilter: LibraryKindFilter = LibraryKindFilter.ALL,
    val watchStatus: WatchStatusValue? = null,
    val airingStatus: AiringStatus? = null,
    val minRating: Int? = null, // 60, 70, 80 (out of 100)
    val genres: Set<String> = emptySet(),
    val availableOnly: Boolean = false,
) {
    /** Filters set besides the kind, which has its own chip. */
    val extraFilterCount: Int
        get() = listOfNotNull(watchStatus, airingStatus, minRating).size + genres.size + (if (availableOnly) 1 else 0)

    val activeCount: Int get() = extraFilterCount + (if (kindFilter != LibraryKindFilter.ALL) 1 else 0)

    // Picking the value already set clears it.
    fun toggleWatchStatus(status: WatchStatusValue) = copy(watchStatus = status.takeIf { it != watchStatus })
    fun toggleAiringStatus(status: AiringStatus) = copy(airingStatus = status.takeIf { it != airingStatus })
    fun toggleMinRating(rating: Int) = copy(minRating = rating.takeIf { it != minRating })
    fun toggleGenre(genre: String) = copy(genres = if (genre in genres) genres - genre else genres + genre)

    fun toODataClauses(includeWatchStatus: Boolean = true): List<String> = buildList {
        kindFilter.apiFilter?.let { add(it) }
        if (includeWatchStatus) {
            watchStatus?.let { add("watchStatus eq ${it.apiValue}") }
        }
        airingStatus?.let { add("status eq ${it.apiValue}") }
        minRating?.let { add("rating:themoviedatabase ge $it") }
        genres.sorted().forEach { add("genres has ${it.lowercase(Locale.ROOT)}") }
        if (availableOnly) add("isAvailable eq true")
    }

    companion object {
        val ALL_GENRES = listOf(
            "action", "adventure", "animation", "comedy", "crime", "documentary", "drama", "family",
            "fantasy", "history", "horror", "music", "mystery", "romance", "science-fiction", "thriller",
            "war", "western", "kids", "reality", "politics", "soap", "talk",
        )
        val MIN_RATING_OPTIONS = listOf(60 to "6+", 70 to "7+", 80 to "8+")
    }
}
