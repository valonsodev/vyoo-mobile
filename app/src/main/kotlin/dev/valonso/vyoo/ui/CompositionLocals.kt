package dev.valonso.vyoo.ui

import androidx.compose.runtime.staticCompositionLocalOf
import dev.valonso.vyoo.data.api.Artwork

/** Artwork URLs for the active server and the artwork language the user prefers. */
val LocalArtwork = staticCompositionLocalOf { Artwork(baseUrl = "", preferOriginal = false) }
