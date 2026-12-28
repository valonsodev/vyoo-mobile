package dev.valonso.vyoo.data.api

import androidx.compose.runtime.Immutable
import dev.valonso.vyoo.data.model.CollectionRef
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.KImage
import dev.valonso.vyoo.data.model.Show

enum class ImageQuality(val queryValue: String) {
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high"),
}

/** Picks a title's artwork and gives the URL a server serves it at. Null when there is none. */
@Immutable
data class Artwork(private val baseUrl: String, private val preferOriginal: Boolean) {

    fun poster(show: Show, quality: ImageQuality = ImageQuality.MEDIUM): String? =
        image(show.bestPoster(preferOriginal), quality)

    fun logo(show: Show): String? = image(show.bestLogo(preferOriginal), ImageQuality.MEDIUM)

    fun backdrop(show: Show, quality: ImageQuality = ImageQuality.MEDIUM): String? =
        image(show.bestBackdrop(preferOriginal), quality)

    fun backdrop(collection: CollectionRef, quality: ImageQuality = ImageQuality.MEDIUM): String? =
        image(collection.bestBackdrop(), quality)

    fun thumbnail(entry: Entry, quality: ImageQuality = ImageQuality.MEDIUM): String? =
        image(entry.bestThumbnail(preferOriginal), quality)

    fun image(image: KImage?, quality: ImageQuality = ImageQuality.MEDIUM): String? =
        image?.id?.let { url("/api/images/${KyooUrl.encodeSegment(it)}?quality=${quality.queryValue}") }

    fun avatar(userId: String?): String? =
        userId?.let { url("/auth/users/${KyooUrl.encodeSegment(it)}/logo") }

    private fun url(path: String): String? = baseUrl.takeIf { it.isNotBlank() }?.let { KyooUrl.resolve(it, path) }
}
