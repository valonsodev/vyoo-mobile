package dev.valonso.vyoo.ui.detail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.CollectionRef
import dev.valonso.vyoo.data.model.Extra
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.model.StaffRole
import dev.valonso.vyoo.data.model.Studio
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.CollectionBackdropCard
import dev.valonso.vyoo.ui.components.SectionHeader
import dev.valonso.vyoo.ui.components.Shelf
import dev.valonso.vyoo.ui.components.ShowPosterCard
import dev.valonso.vyoo.ui.components.TvFocusRegistry
import dev.valonso.vyoo.ui.components.tvFocusItem
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.textOf

/**
 * What the sections of the page share. [arrived] tells which of them have loaded: it changes when one
 * comes in, possibly above the others.
 */
@Stable
internal class DetailLayout(
    val isTv: Boolean,
    val focusRegistry: TvFocusRegistry,
    val arrived: List<Boolean>,
) {
    val padding: Dp = if (isTv) 40.dp else 16.dp
    val posterWidth: Dp = if (isTv) 154.dp else 124.dp
    val buttonSize: Dp = if (isTv) 44.dp else 48.dp
    val posterSpacing: Dp = if (isTv) 18.dp else 12.dp
}

internal val Show.hasOverview: Boolean get() = !tagline.isNullOrBlank() || !description.isNullOrBlank()

@Composable
internal fun Overview(show: Show, layout: DetailLayout) {
    Column(
        modifier = Modifier
            .padding(horizontal = layout.padding)
            .widthIn(max = 760.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        show.tagline?.takeIf { it.isNotBlank() }?.let { tagline ->
            Text(
                text = tagline,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                maxLines = if (layout.isTv) 1 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
            )
        }
        show.description?.takeIf { it.isNotBlank() }?.let { description ->
            if (layout.isTv) DescriptionText(description, maxLines = 3) else ExpandableDescription(description)
        }
    }
}

@Composable
private fun DescriptionText(
    text: String,
    maxLines: Int,
    modifier: Modifier = Modifier,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) = Text(
    text = text,
    style = MaterialTheme.typography.bodyLarge,
    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    onTextLayout = onTextLayout,
    modifier = modifier,
)

/** Shows a few lines, and the rest when pressed, so that a long description doesn't push the episodes away. */
@Composable
private fun ExpandableDescription(text: String) {
    var isExpanded by rememberSaveable(text) { mutableStateOf(false) }
    // Known once the text is laid out, and kept while it is expanded.
    var isLong by rememberSaveable(text) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = null, indication = null, enabled = isLong) { isExpanded = !isExpanded },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        DescriptionText(
            text = text,
            maxLines = if (isExpanded) Int.MAX_VALUE else 3,
            onTextLayout = { if (!isExpanded) isLong = it.hasVisualOverflow },
        )
        if (isLong) {
            Text(
                text = stringResource(if (isExpanded) R.string.less else R.string.more),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

internal fun LazyListScope.extras(extras: List<Extra>, layout: DetailLayout, onPlay: (Extra) -> Unit) = shelf(
    key = "extras",
    title = textOf(R.string.extras),
    items = extras,
    itemId = { it.id },
    layout = layout,
    spacing = if (layout.isTv) 18.dp else 14.dp,
) { extra, modifier ->
    ExtraDetailCard(
        extra = extra,
        width = if (layout.isTv) 256.dp else 216.dp,
        onClick = { onPlay(extra) },
        modifier = modifier,
    )
}

internal fun LazyListScope.cast(staff: List<StaffRole>, layout: DetailLayout, onOpenPerson: (slug: String) -> Unit) =
    shelf(
        key = "staff",
        title = textOf(R.string.cast_and_crew),
        items = staff,
        itemId = { "${it.staff.id}_${it.kind}_${it.order}" },
        layout = layout,
        spacing = 14.dp,
    ) { role, modifier ->
        StaffCard(
            role = role,
            onClick = { if (role.staff.slug.isNotBlank()) onOpenPerson(role.staff.slug) },
            modifier = modifier,
        )
    }

internal fun LazyListScope.posters(
    key: String,
    title: UiText,
    shows: List<Show>,
    layout: DetailLayout,
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
) = shelf(
    key = key,
    title = title,
    items = shows,
    itemId = { it.id },
    layout = layout,
    spacing = layout.posterSpacing,
) { show, modifier ->
    ShowPosterCard(
        show = show,
        posterUrl = LocalArtwork.current.poster(show),
        width = layout.posterWidth,
        onClick = { onOpenShow(show.kind, show.slug) },
        modifier = modifier,
    )
}

internal fun LazyListScope.parentCollection(
    collection: CollectionRef,
    layout: DetailLayout,
    onOpenShow: (kind: ShowKind, slug: String) -> Unit,
) = section("parent_collection", layout) {
    Column(
        modifier = Modifier.padding(horizontal = layout.padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SectionHeader(title = stringResource(R.string.part_of_a_collection))
        CollectionBackdropCard(
            show = remember(collection) { collection.toShow() },
            backdropUrl = LocalArtwork.current.backdrop(collection),
            width = if (layout.isTv) 300.dp else 260.dp,
            onClick = { onOpenShow(ShowKind.COLLECTION, collection.slug) },
            modifier = Modifier.tvFocusItem(layout.focusRegistry, "parent_collection"),
        )
    }
}

private fun CollectionRef.toShow() = Show(
    kind = ShowKind.COLLECTION,
    id = id.ifBlank { slug },
    slug = slug,
    name = name,
)

internal fun LazyListScope.studiosAndTags(
    studios: List<Studio>,
    tags: List<String>,
    layout: DetailLayout,
    onOpenStudio: (slug: String) -> Unit,
) {
    if (studios.isEmpty() && tags.isEmpty()) return
    section("studios_and_tags", layout) {
        Column(
            modifier = Modifier
                .padding(horizontal = layout.padding)
                .widthIn(max = 820.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (studios.isNotEmpty()) {
                SectionHeader(title = stringResource(if (studios.size == 1) R.string.studio else R.string.studios))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    studios.forEach { studio ->
                        AdaptiveChip(
                            label = studio.name,
                            selected = false,
                            onClick = { onOpenStudio(studio.slug) },
                            modifier = Modifier.tvFocusItem(layout.focusRegistry, "studio:${studio.slug}"),
                        )
                    }
                }
            }
            if (tags.isNotEmpty()) Tags(tags)
        }
    }
}

@Composable
private fun Tags(tags: List<String>) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val hiddenCount = tags.size - COLLAPSED_TAGS
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        (if (showAll) tags else tags.take(COLLAPSED_TAGS)).forEach { tag ->
            StaticLabel(tag, cornerRadius = 4.dp, horizontalPadding = 8.dp, verticalPadding = 4.dp)
        }
        if (hiddenCount > 0) {
            // One button for both ways, so that pressing it never drops TV focus.
            AdaptiveChip(
                label = if (showAll) stringResource(R.string.show_less) else stringResource(R.string.show_more_count, hiddenCount),
                selected = false,
                onClick = { showAll = !showAll },
            )
        }
    }
}

/** A titled row of cards that scrolls sideways. Shows nothing without [items]. */
private fun <T> LazyListScope.shelf(
    key: String,
    title: UiText,
    items: List<T>,
    itemId: (T) -> String,
    layout: DetailLayout,
    spacing: Dp,
    card: @Composable (item: T, modifier: Modifier) -> Unit,
) {
    if (items.isEmpty()) return
    section(key, layout) {
        Shelf(
            title = title.asString(),
            items = items,
            // The index tells apart items listed twice, such as an actor with several roles.
            itemKey = { index, item -> "$key:${itemId(item)}_$index" },
            focusRegistry = layout.focusRegistry,
            spacing = spacing,
            sidePadding = layout.padding,
            card = card,
        )
    }
}

/** A section below the episodes. */
private fun LazyListScope.section(key: String, layout: DetailLayout, content: @Composable () -> Unit) =
    item(key = key) {
        Box(Modifier.staysInViewWhileFocused(layout)) { content() }
    }

/** On TV, scrolls back to a section with focus that another one, arriving above it, has pushed down. */
@Composable
private fun Modifier.staysInViewWhileFocused(layout: DetailLayout): Modifier {
    if (!layout.isTv) return this
    val requester = remember { BringIntoViewRequester() }
    var hasFocus by remember { mutableStateOf(false) }
    LaunchedEffect(layout.arrived) {
        if (hasFocus) {
            withFrameNanos { }
            requester.bringIntoView()
        }
    }
    return bringIntoViewRequester(requester).onFocusChanged { hasFocus = it.hasFocus }
}

private const val COLLAPSED_TAGS = 8
