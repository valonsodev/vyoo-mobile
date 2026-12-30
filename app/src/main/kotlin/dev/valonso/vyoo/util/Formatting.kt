package dev.valonso.vyoo.util

import dev.valonso.vyoo.R
import java.util.Locale

fun formatDurationSeconds(seconds: Long): String {
    if (seconds <= 0) return "0:00"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

fun formatRuntimeMinutes(minutes: Double?): UiText? {
    val mins = minutes?.toInt()?.takeIf { it > 0 } ?: return null
    val h = mins / 60
    val m = mins % 60
    return when {
        h > 0 && m > 0 -> textOf(R.string.duration_hours_minutes, h, m)
        h > 0 -> textOf(R.string.duration_hours, h)
        else -> textOf(R.string.duration_minutes, m)
    }
}

fun formatTimeLeft(minutes: Double?): UiText? = formatRuntimeMinutes(minutes)?.let { textOf(R.string.time_left, it) }

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var idx = 0
    while (value >= 1024.0 && idx < units.lastIndex) {
        value /= 1024.0
        idx++
    }
    return if (idx == 0) "$bytes B" else String.format(Locale.getDefault(), "%.1f %s", value, units[idx])
}

/** The name of a genre, from what the server calls it. */
fun genreLabel(genre: String): UiText = GENRES[genre.lowercase(Locale.ROOT)]?.let { textOf(it) }
    ?: genre.replace('-', ' ').replaceFirstChar { it.titlecase(Locale.getDefault()) }.asText()

/** What someone did in a title, from what the server calls it. */
fun staffRoleLabel(kind: String): UiText? = STAFF_ROLES[kind.lowercase(Locale.ROOT)]?.let { textOf(it) }
    ?: kind.replaceFirstChar { it.titlecase(Locale.getDefault()) }.ifBlank { null }?.asText()

private val STAFF_ROLES = mapOf(
    "actor" to R.string.role_actor,
    "director" to R.string.role_director,
    "writer" to R.string.role_writer,
    // Spelled so by the server.
    "writter" to R.string.role_writer,
    "producer" to R.string.role_producer,
    "music" to R.string.role_music,
    "crew" to R.string.role_crew,
    "other" to R.string.role_other,
)

private val GENRES = mapOf(
    "action" to R.string.genre_action,
    "adventure" to R.string.genre_adventure,
    "animation" to R.string.genre_animation,
    "comedy" to R.string.genre_comedy,
    "crime" to R.string.genre_crime,
    "documentary" to R.string.genre_documentary,
    "drama" to R.string.genre_drama,
    "family" to R.string.genre_family,
    "fantasy" to R.string.genre_fantasy,
    "history" to R.string.genre_history,
    "horror" to R.string.genre_horror,
    "music" to R.string.genre_music,
    "mystery" to R.string.genre_mystery,
    "romance" to R.string.genre_romance,
    "science-fiction" to R.string.genre_science_fiction,
    "thriller" to R.string.genre_thriller,
    "war" to R.string.genre_war,
    "western" to R.string.genre_western,
    "kids" to R.string.genre_kids,
    "reality" to R.string.genre_reality,
    "politics" to R.string.genre_politics,
    "soap" to R.string.genre_soap,
    "talk" to R.string.genre_talk,
)
