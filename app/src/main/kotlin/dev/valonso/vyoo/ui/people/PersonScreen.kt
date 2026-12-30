package dev.valonso.vyoo.ui.people

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.ImageQuality
import dev.valonso.vyoo.data.model.PersonRole
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.ArtworkCard
import dev.valonso.vyoo.ui.components.ArtworkPageHeader
import dev.valonso.vyoo.ui.components.CardGrid
import dev.valonso.vyoo.ui.components.POSTER_RATIO
import dev.valonso.vyoo.ui.components.PersonPortrait
import dev.valonso.vyoo.ui.components.StateMessagePanel
import dev.valonso.vyoo.ui.components.fullWidthItem
import dev.valonso.vyoo.ui.components.rememberTvFocusRegistry
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.staffRoleLabel

/** An actor or crew member, and what they worked on. */
@Composable
fun PersonScreen(
    viewModel: PersonViewModel,
    onBack: () -> Unit,
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val artwork = LocalArtwork.current
    val focusRegistry = rememberTvFocusRegistry()

    DetailPage(
        content = state.person,
        isLoading = state.isLoading,
        isOffline = state.isOffline,
        error = state.errorMessage?.asString(),
        errorTitle = stringResource(R.string.couldnt_load_person),
        focusRegistry = focusRegistry,
        onRetry = viewModel::load,
        onBack = onBack,
    ) { person ->
        CardGrid(topPadding = 0.dp, bottomPadding = detailPageBottomPadding) {
            fullWidthItem("person_header") {
                ArtworkPageHeader(
                    backdropUrl = remember(artwork, state.roles) {
                        state.roles.firstNotNullOfOrNull { artwork.backdrop(it.show, ImageQuality.HIGH) }
                    },
                    title = person.name,
                    subtitle = person.latinName?.takeIf { it.isNotBlank() && it != person.name }
                        ?: pluralStringResource(R.plurals.title_count, state.roles.size, state.roles.size),
                    onBack = onBack,
                    backModifier = Modifier.tvFocusItem(focusRegistry, "back"),
                    leadingAvatar = {
                        PersonPortrait(person.name, artwork.image(person.image), if (LocalIsTv.current) 84.dp else 68.dp)
                    },
                )
            }
            if (state.hasBothTabs) {
                fullWidthItem("role_tabs") {
                    LazyRow(
                        contentPadding = PaddingValues(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(PersonRoleTab.entries, key = { it.name }) { tab ->
                            AdaptiveChip(
                                label = stringResource(
                                    R.string.label_with_count,
                                    stringResource(tab.label),
                                    state.rolesIn(tab).size,
                                ),
                                selected = state.selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                modifier = Modifier.tvFocusItem(focusRegistry, "tab:${tab.name}"),
                            )
                        }
                    }
                }
            }
            if (state.visibleRoles.isEmpty()) {
                fullWidthItem("no_roles") {
                    StateMessagePanel(
                        stringResource(R.string.no_titles_yet),
                        stringResource(R.string.no_credits_found, person.name),
                    )
                }
            }
            // Someone can be credited twice for the same thing, so only the index tells them apart.
            itemsIndexed(
                items = state.visibleRoles,
                key = { index, role -> "${role.show.id}_${role.kind}_$index" },
                contentType = { _, _ -> "role" },
            ) { _, role ->
                RoleCard(
                    role = role,
                    onClick = { onOpenShow(role.show.kind, role.show.slug) },
                    modifier = Modifier.tvFocusItem(focusRegistry, "role:${role.id}:${role.show.id}:${role.kind}"),
                )
            }
        }
    }
}

@Composable
private fun RoleCard(role: PersonRole, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val credit = role.character?.name?.ifBlank { null } ?: staffRoleLabel(role.kind)?.asString()
    ArtworkCard(
        title = role.show.name,
        subtitle = listOfNotNull(credit, role.show.yearLabel()).joinToString(", "),
        imageUrl = LocalArtwork.current.poster(role.show),
        aspectRatio = POSTER_RATIO,
        onClick = onClick,
        modifier = modifier,
    )
}
