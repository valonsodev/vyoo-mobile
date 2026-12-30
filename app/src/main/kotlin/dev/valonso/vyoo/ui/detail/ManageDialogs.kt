package dev.valonso.vyoo.ui.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.Entry
import dev.valonso.vyoo.data.model.MetadataMatch
import dev.valonso.vyoo.data.model.Show
import dev.valonso.vyoo.data.model.VideoInfo
import dev.valonso.vyoo.data.model.VideoMapping
import dev.valonso.vyoo.data.repo.RemapPlan
import dev.valonso.vyoo.ui.components.AdaptiveDialogButton
import dev.valonso.vyoo.ui.components.CheckRow
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.components.DialogMessage
import dev.valonso.vyoo.ui.components.DialogSearchField
import dev.valonso.vyoo.ui.components.ListDialog
import dev.valonso.vyoo.ui.components.ListDialogRow
import dev.valonso.vyoo.ui.components.produceQuery
import dev.valonso.vyoo.ui.components.tvReadableRow
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.formatBytes
import dev.valonso.vyoo.util.formatDurationSeconds
import dev.valonso.vyoo.util.joinText
import dev.valonso.vyoo.util.pluralOf
import dev.valonso.vyoo.util.textOf
import dev.valonso.vyoo.util.userMessage
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/** Lets the server rest while a search is being typed. */
private const val SEARCH_DELAY_MS = 250L

private const val MAX_FILES_LISTED = 8

@Composable
internal fun MediaFileInfoDialog(videoSlug: String, viewModel: ShowDetailViewModel, onDismiss: () -> Unit) {
    val result by produceQuery(videoSlug) { viewModel.fileInfo(videoSlug) }
    val fields = remember(result) { result?.getOrNull()?.fields() }
    val firstField = remember { FocusRequester() }
    if (LocalIsTv.current) {
        LaunchedEffect(fields) {
            if (!fields.isNullOrEmpty()) {
                withFrameNanos { }
                runCatching { firstField.requestFocus() }
            }
        }
    }
    ListDialog(
        stringResource(R.string.file_info),
        onDismiss,
        error = result?.exceptionOrNull()?.userMessage(R.string.something_went_wrong)?.asString(),
        showCloseOnTv = false,
    ) {
        if (result == null) loadingRow()
        if (fields != null) {
            itemsIndexed(fields) { index, (label, value) ->
                Column(
                    modifier = Modifier
                        .then(if (index == 0) Modifier.focusRequester(firstField) else Modifier)
                        .fillMaxWidth()
                        .tvReadableRow()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(label.asString(), style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = value.asString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (fields.isEmpty()) item { DialogMessage(stringResource(R.string.no_file_information_is_available)) }
        }
    }
}

/** What is known of a file, as labels and values. */
private fun VideoInfo.fields(): List<Pair<UiText, UiText>> = buildList {
    path?.let { add(textOf(R.string.file) to it.asText()) }
    container?.let { add(textOf(R.string.container) to it.asText()) }
    duration?.let { add(textOf(R.string.duration) to formatDurationSeconds(it.toLong()).asText()) }
    this@fields.size?.let { add(textOf(R.string.size) to formatBytes(it).asText()) }
    videos.forEachIndexed { index, track ->
        val resolution = if (track.width != null && track.height != null) "${track.width} × ${track.height}" else null
        add(textOf(R.string.video_number, index + 1) to listOfNotNull(track.title, track.codec, resolution).joinToString(", ").asText())
    }
    audios.forEachIndexed { index, track ->
        val channels = track.channels?.let { pluralOf(R.plurals.channel_count, it) }
        val details = listOfNotNull(track.title, track.language, track.codec).map(String::asText) + listOfNotNull(channels)
        add(textOf(R.string.audio_number, index + 1) to (details.joinText(", ") ?: "".asText()))
    }
    subtitles.forEachIndexed { index, track -> add(textOf(R.string.subtitles_number, index + 1) to track.displayLabel()) }
}.filter { (_, value) -> value != "".asText() }

@Composable
internal fun RemapTitleDialog(
    show: Show,
    state: ShowDetailUiState,
    viewModel: ShowDetailViewModel,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf(show.name) }
    var selected by remember { mutableStateOf<MetadataMatch?>(null) }
    // The page closes by itself when the title is gone, but not if the server turned it into the new one.
    val openedAt = remember { state.mappingRevision }
    LaunchedEffect(state.mappingRevision) { if (state.mappingRevision != openedAt) onDismiss() }

    (state.remap as? RemapStep.Review)?.let { review ->
        RemapReviewDialog(
            plan = review.plan,
            onConfirm = { viewModel.confirmRemap(review.plan) },
            onDismiss = viewModel::cancelRemap,
        )
        return
    }
    selected?.let { target ->
        val name = target.name + target.year?.let { " ($it)" }.orEmpty()
        val isAdding = state.remap == RemapStep.Adding
        ConfirmDialog(
            title = stringResource(R.string.remap_question, show.name),
            description = if (isAdding) {
                stringResource(R.string.remap_waiting, name)
            } else {
                stringResource(R.string.remap_description, name, show.name)
            },
            action = stringResource(R.string.remap),
            onConfirm = { viewModel.remapShow(target) },
            onDismiss = {
                if (isAdding) viewModel.cancelRemap()
                if (isAdding || !state.isManaging) {
                    viewModel.clearManagementError()
                    selected = null
                }
            },
            busy = state.isManaging,
            canDismiss = isAdding || !state.isManaging,
            error = state.managementError?.asString(),
        )
        return
    }

    val term = query.trim()
    val matches by produceQuery(term) {
        if (term.isEmpty()) return@produceQuery emptyList()
        delay(SEARCH_DELAY_MS)
        viewModel.searchProviders(term)
    }
    ListDialog(
        stringResource(R.string.remap_title),
        onDismiss,
        error = matches?.exceptionOrNull()?.userMessage(R.string.something_went_wrong)?.asString(),
    ) {
        item { DialogSearchField(query, { query = it }, stringResource(R.string.search_metadata_providers)) }
        if (matches == null) loadingRow()
        matches?.getOrNull()?.let { results ->
            if (results.isEmpty() && term.isNotEmpty()) item { DialogMessage(stringResource(R.string.no_matching_titles_error)) }
            // The scanner can only add a title it has a provider's id for.
            items(results.filter { it.providerIds.isNotEmpty() }) { match ->
                ListDialogRow(match.name, { selected = match }, match.year?.toString())
            }
        }
    }
}

/** Asks what to do about the files that have no place in the new title. */
@Composable
private fun RemapReviewDialog(plan: RemapPlan, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val files = plan.misfits
    val listed = files.take(MAX_FILES_LISTED).joinToString("\n") { it.substringAfterLast('/') }
    val more = (files.size - MAX_FILES_LISTED).takeIf { it > 0 }?.let { "\n" + stringResource(R.string.and_more_files, it) }.orEmpty()
    ConfirmDialog(
        title = pluralStringResource(R.plurals.misfit_files_title, files.size, files.size),
        description = stringResource(R.string.misfit_files_description, plan.to.name, listed + more),
        action = stringResource(R.string.remap_anyway),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun VideoMappingsDialog(
    show: Show,
    state: ShowDetailUiState,
    viewModel: ShowDetailViewModel,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    // Saving a mapping goes back to the list.
    var selected by remember(state.mappingRevision) { mutableStateOf<VideoMapping?>(null) }
    selected?.let { video ->
        EditVideoMappingDialog(show, video, state, viewModel) { if (!state.isManaging) selected = null }
        return
    }

    val term = query.trim()
    val videos by produceQuery(state.mappingRevision, term) {
        if (term.isNotEmpty()) delay(SEARCH_DELAY_MS)
        viewModel.findVideos(term)
    }
    ListDialog(
        stringResource(R.string.video_mappings),
        onDismiss,
        error = videos?.exceptionOrNull()?.userMessage(R.string.something_went_wrong)?.asString(),
    ) {
        item { DialogSearchField(query, { query = it }, stringResource(R.string.search_all_server_files)) }
        if (term.isEmpty()) item { DialogMessage(stringResource(R.string.linked_files)) }
        if (videos == null) loadingRow()
        videos?.getOrNull()?.let { results ->
            if (results.isEmpty()) item {
                DialogMessage(
                    stringResource(if (term.isEmpty()) R.string.no_linked_files_search_to_link_a else R.string.no_files_match_your_search),
                )
            }
            items(results, key = { it.id }) { mapping -> ListDialogRow(mapping.path, { selected = mapping }) }
        }
    }
}

/** The [entries] of a title a file can be linked to and, of those, the [linked] ones. Both hold slugs. */
private class MappingChoices(show: Show, val entries: List<Entry>, linkedAnywhere: Set<String>) {
    val slugs: Set<String> = if (show.isMovie) setOf(show.slug) else entries.mapTo(HashSet()) { it.slug }
    val linked: Set<String> = linkedAnywhere intersect slugs
}

@Composable
private fun EditVideoMappingDialog(
    show: Show,
    video: VideoMapping,
    state: ShowDetailUiState,
    viewModel: ShowDetailViewModel,
    onDismiss: () -> Unit,
) {
    val result by produceQuery(video.id) {
        coroutineScope {
            val linked = async { viewModel.linkedEntries(video.id) }
            MappingChoices(show, viewModel.allEntries(), linked.await())
        }
    }
    val choices = result?.getOrNull()
    var selected by remember(choices) { mutableStateOf(choices?.linked.orEmpty()) }
    fun toggle(slug: String) {
        if (!state.isManaging) selected = if (slug in selected) selected - slug else selected + slug
    }
    ListDialog(
        stringResource(R.string.edit_video_mapping),
        onDismiss,
        busy = state.isManaging,
        error = (state.managementError ?: result?.exceptionOrNull()?.userMessage(R.string.something_went_wrong))?.asString(),
    ) {
        item { DialogMessage(video.path) }
        if (result == null) loadingRow()
        if (choices != null) {
            if (show.isMovie) {
                item { CheckRow(show.name, show.slug in selected, onToggle = { toggle(show.slug) }) }
            } else {
                if (choices.entries.isEmpty()) item { DialogMessage(stringResource(R.string.this_series_has_no_episodes_to_link)) }
                items(choices.entries, key = { it.slug }) { entry ->
                    val label = listOfNotNull(entry.displayCode(), entry.displayTitle()).distinct().map { it.asString() }.joinToString(", ")
                    CheckRow(label, entry.slug in selected, onToggle = { toggle(entry.slug) })
                }
            }
            item {
                AdaptiveDialogButton(
                    stringResource(R.string.save_mapping),
                    { viewModel.saveVideoMapping(video.id, choices.slugs, selected) },
                    enabled = !state.isManaging && selected != choices.linked,
                )
            }
        }
    }
}

private fun LazyListScope.loadingRow() = item { CircularProgressIndicator(Modifier.padding(16.dp)) }
