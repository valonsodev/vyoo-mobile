package dev.valonso.vyoo.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.ui.components.PosterFallback
import dev.valonso.vyoo.ui.theme.VyooColors
import java.io.File

/** The artwork saved with a download, over its title in case there is none. */
@Composable
internal fun DownloadArtwork(
    download: DownloadEntity,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    Box(modifier.aspectRatio(16f / 9f).clipToBounds().background(VyooColors.SurfaceRaised)) {
        PosterFallback(download.showName)
        (download.thumbnailPath ?: download.posterPath)?.let { path ->
            AsyncImage(
                model = File(path),
                contentDescription = download.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        overlay()
    }
}
