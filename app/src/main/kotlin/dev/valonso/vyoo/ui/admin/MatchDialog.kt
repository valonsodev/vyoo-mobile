package dev.valonso.vyoo.ui.admin

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.model.GuessedEpisode
import dev.valonso.vyoo.data.model.MatchCandidate
import dev.valonso.vyoo.data.model.ShowKind
import dev.valonso.vyoo.data.model.UnmatchedVideo
import dev.valonso.vyoo.ui.components.AdaptiveDialogButton
import dev.valonso.vyoo.ui.components.ConfirmDialog
import dev.valonso.vyoo.ui.components.DialogMessage
import dev.valonso.vyoo.ui.components.DialogSearchField
import dev.valonso.vyoo.ui.components.ListDialog
import dev.valonso.vyoo.ui.components.ListDialogRow
import dev.valonso.vyoo.ui.components.produceQuery
import dev.valonso.vyoo.util.asString
import dev.valonso.vyoo.util.userMessage
import kotlinx.coroutines.delay

/** Where to search: among titles of [kind] at the metadata providers, or in the library without one. */
private enum class MatchSource(@param:StringRes val label: Int, val kind: ShowKind?) {
    LIBRARY(R.string.library, null),
    MOVIE(R.string.movie, ShowKind.MOVIE),
    SERIE(R.string.series, ShowKind.SERIE),
}

private val UnmatchedVideo.fileName: String get() = path.substringAfterLast('/')

/** Finds the title [video] is of, or a title to add to the library when it is null. */
@Composable
internal fun MatchDialog(
    video: UnmatchedVideo?,
    state: AdminUiState,
    viewModel: AdminViewModel,
    onDismiss: () -> Unit,
) {
    var source by remember { mutableStateOf(if (video == null) MatchSource.SERIE else MatchSource.LIBRARY) }
    var query by remember { mutableStateOf(video?.guess?.title.orEmpty()) }
    // A title picked that needs one more answer before it is matched.
    var picked by remember { mutableStateOf<MatchCandidate?>(null) }
    // A series tried with the numbers in the file's name. If it has no such episode, the user can correct them.
    var guessed by remember { mutableStateOf<MatchCandidate.InLibrary?>(null) }
    val unpick = {
        if (!state.edit.busy) {
            picked = null
            guessed = null
            viewModel.clearEditError()
        }
    }
    LaunchedEffect(state.edit.error) { if (state.edit.error != null && picked == null) picked = guessed }

    when (val candidate = picked) {
        is MatchCandidate.InLibrary -> EpisodeDialog(
            showName = candidate.show.name,
            guess = video?.guess?.episodes?.firstOrNull { it.episode != null },
            busy = state.edit.busy,
            error = state.edit.error?.asString(),
            onConfirm = { episode -> if (video != null) viewModel.link(video, candidate, listOf(episode)) },
            onDismiss = unpick,
        )
        is MatchCandidate.FromProvider -> AddTitleDialog(
            candidate = candidate,
            video = video,
            busy = state.edit.busy,
            error = state.edit.error?.asString(),
            onConfirm = { viewModel.add(video, candidate) },
            onDismiss = unpick,
        )
        null -> MatchSearchDialog(
            video = video,
            source = source,
            onSourceChange = { source = it },
            query = query,
            onQueryChange = { query = it },
            state = state,
            viewModel = viewModel,
            onPick = { result ->
                val needsEpisode = result is MatchCandidate.InLibrary && result.show.isSerie &&
                    video?.guess?.episodes.orEmpty().none { it.episode != null }
                when {
                    state.edit.busy -> Unit
                    result is MatchCandidate.FromProvider || needsEpisode -> {
                        viewModel.clearEditError()
                        picked = result
                    }
                    result is MatchCandidate.InLibrary && video != null -> {
                        guessed = result.takeIf { it.show.isSerie }
                        viewModel.link(video, result)
                    }
                }
            },
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun MatchSearchDialog(
    video: UnmatchedVideo?,
    source: MatchSource,
    onSourceChange: (MatchSource) -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    state: AdminUiState,
    viewModel: AdminViewModel,
    onPick: (MatchCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    val term = query.trim()
    val results by produceQuery(source, term) {
        if (term.isEmpty()) return@produceQuery emptyList()
        delay(SEARCH_DEBOUNCE_MS)
        if (source.kind == null) viewModel.searchLibrary(term) else viewModel.searchProviders(source.kind, term)
    }
    ListDialog(
        title = if (video == null) stringResource(R.string.add_a_title) else stringResource(R.string.match_file, video.fileName),
        onDismiss = onDismiss,
        busy = state.edit.busy,
        error = (state.edit.error ?: results?.exceptionOrNull()?.userMessage(R.string.something_went_wrong))?.asString(),
    ) {
        if (video != null) item { DialogMessage(video.path) }
        item {
            // Without a file there is nothing to link to a title already in the library.
            val sources = if (video == null) MatchSource.entries - MatchSource.LIBRARY else MatchSource.entries
            SourcePicker(sources, source, onSourceChange)
        }
        item {
            val label = stringResource(if (source == MatchSource.LIBRARY) R.string.search_your_library else R.string.search_metadata_providers)
            DialogSearchField(query, onQueryChange, label)
        }
        if (term.isEmpty()) return@ListDialog
        if (results == null) item { CircularProgressIndicator(Modifier.padding(16.dp)) }
        val candidates = results?.getOrNull() ?: return@ListDialog
        if (candidates.isEmpty()) item { DialogMessage(stringResource(R.string.no_results)) }
        items(candidates) { candidate -> CandidateRow(candidate, onClick = { onPick(candidate) }) }
    }
}

@Composable
private fun SourcePicker(sources: List<MatchSource>, selected: MatchSource, onSelect: (MatchSource) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        sources.forEachIndexed { index, source ->
            SegmentedButton(
                selected = source == selected,
                onClick = { onSelect(source) },
                shape = SegmentedButtonDefaults.itemShape(index, sources.size),
            ) { Text(stringResource(source.label), maxLines = 1) }
        }
    }
}

@Composable
private fun CandidateRow(candidate: MatchCandidate, onClick: () -> Unit) {
    when (candidate) {
        is MatchCandidate.InLibrary -> {
            val show = candidate.show
            val kind = stringResource(if (show.isMovie) R.string.movie else R.string.series)
            ListDialogRow(show.name, onClick, detail = listOfNotNull(kind, show.yearLabel()).joinToString(", "))
        }
        is MatchCandidate.FromProvider ->
            ListDialogRow(candidate.match.name, onClick, detail = candidate.match.year?.toString())
    }
}

/** Asks which episode a file is, when its name doesn't say or, as in [guess], says one that doesn't exist. */
@Composable
private fun EpisodeDialog(
    showName: String,
    guess: GuessedEpisode?,
    busy: Boolean,
    error: String?,
    onConfirm: (GuessedEpisode) -> Unit,
    onDismiss: () -> Unit,
) {
    var season by remember { mutableStateOf(guess?.season?.toString().orEmpty()) }
    var episode by remember { mutableStateOf(guess?.episode?.toString().orEmpty()) }
    val seasonNumber = season.toIntOrNull()
    val episodeNumber = episode.toIntOrNull()?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.match_an_episode_of, showName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogSearchField(season, { season = it.filter(Char::isDigit) }, stringResource(R.string.season))
                DialogSearchField(episode, { episode = it.filter(Char::isDigit) }, stringResource(R.string.episode))
                Text(
                    stringResource(R.string.use_season_0_for_specials_leave_the),
                    style = MaterialTheme.typography.bodySmall,
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            AdaptiveDialogButton(
                stringResource(R.string.match),
                onClick = { onConfirm(GuessedEpisode(seasonNumber, episodeNumber)) },
                enabled = !busy && episodeNumber != null && (season.isBlank() || seasonNumber != null),
            )
        },
        dismissButton = {
            AdaptiveDialogButton(
                stringResource(R.string.cancel),
                onDismiss,
                enabled = !busy,
                primary = false,
                initialFocus = true,
            )
        },
    )
}

/** Confirms adding a title from a provider, since that creates it on the server for everyone. */
@Composable
private fun AddTitleDialog(
    candidate: MatchCandidate.FromProvider,
    video: UnmatchedVideo?,
    busy: Boolean,
    error: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val name = candidate.match.name + candidate.match.year?.let { " ($it)" }.orEmpty()
    ConfirmDialog(
        title = stringResource(R.string.add_question, name),
        description = if (video == null) {
            stringResource(R.string.scanner_adds)
        } else {
            stringResource(R.string.scanner_adds_and_links, video.fileName)
        },
        action = stringResource(R.string.add),
        destructive = false,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        busy = busy,
        error = error,
    )
}

private const val SEARCH_DEBOUNCE_MS = 300L
