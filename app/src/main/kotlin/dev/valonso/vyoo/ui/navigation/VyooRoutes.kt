package dev.valonso.vyoo.ui.navigation

import androidx.navigation3.runtime.NavKey
import dev.valonso.vyoo.data.model.ShowKind
import kotlinx.serialization.Serializable

@Serializable
data class SetupRoute(val allowCancel: Boolean = false) : NavKey

@Serializable
data object MainRoute : NavKey

@Serializable
data class ShowDetailRoute(
    val kind: ShowKind,
    val slug: String,
) : NavKey

@Serializable
data object SearchRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data object SubtitleStyleRoute : NavKey

@Serializable
data object AboutRoute : NavKey

@Serializable
data object AdminRoute : NavKey

@Serializable
data class PersonRoute(val slug: String) : NavKey

@Serializable
data class StudioRoute(val slug: String) : NavKey

@Serializable
data object HistoryRoute : NavKey
