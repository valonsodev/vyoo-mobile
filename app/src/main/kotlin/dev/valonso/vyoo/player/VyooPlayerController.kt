package dev.valonso.vyoo.player

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.Artwork
import dev.valonso.vyoo.data.api.CatalogApi
import dev.valonso.vyoo.data.api.SessionHolder
import dev.valonso.vyoo.data.api.VideoApi
import dev.valonso.vyoo.data.db.DownloadEntity
import dev.valonso.vyoo.data.downloads.DownloadRepository
import dev.valonso.vyoo.data.downloads.ProgressRepository
import dev.valonso.vyoo.data.model.HistoryItem
import dev.valonso.vyoo.data.prefs.AppSettings
import dev.valonso.vyoo.data.prefs.SettingsStore
import dev.valonso.vyoo.data.prefs.StreamQualityPreference
import dev.valonso.vyoo.data.prefs.SubtitleStyleSettings
import dev.valonso.vyoo.data.repo.TrackPreferences
import dev.valonso.vyoo.subtitles.CustomFont
import dev.valonso.vyoo.subtitles.CustomFontStore
import dev.valonso.vyoo.subtitles.SubtitleFontCache
import dev.valonso.vyoo.subtitles.SubtitleTypefaces
import dev.valonso.vyoo.util.ApplicationScope
import dev.valonso.vyoo.util.UiText
import dev.valonso.vyoo.util.asText
import dev.valonso.vyoo.util.formatRuntimeMinutes
import dev.valonso.vyoo.util.joinText
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.textOf
import dev.valonso.vyoo.util.userMessage
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import io.github.peerless2012.ass.media.AssHandler
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import timber.log.Timber

/**
 * Plays videos and what follows them: picks the stream and tracks, reports progress, skips chapters
 * and moves on to the next episode. Main thread only.
 */
@OptIn(UnstableApi::class)
@AssistedInject
class VyooPlayerController(
    @Assisted initialSettings: AppSettings,
    private val context: Context,
    okHttpClient: OkHttpClient,
    private val videos: VideoApi,
    catalog: CatalogApi,
    private val downloads: DownloadRepository,
    private val progressRepository: ProgressRepository,
    private val trackPreferences: TrackPreferences,
    private val sessions: SessionHolder,
    private val settings: SettingsStore,
    private val subtitleFonts: SubtitleFontCache,
    private val fontStore: CustomFontStore,
    private val appScope: ApplicationScope,
) {
    // An unexpected failure in one task is logged, not fatal.
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, e ->
            Timber.e(e, "Player task failed")
        },
    )

    private val _state = MutableStateFlow(
        PlayerUiState(currentQuality = initialSettings.defaultQuality, settings = initialSettings),
    )
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    /** Preview frames for the seek bar of the current video, once loaded; null offline or when the server has none. */
    private val _thumbnails = MutableStateFlow<SeekThumbnails?>(null)
    val thumbnails: StateFlow<SeekThumbnails?> = _thumbnails.asStateFlow()

    private val _customFonts = MutableStateFlow(emptyList<CustomFont>())
    val customFonts: StateFlow<List<CustomFont>> = _customFonts.asStateFlow()

    private val episodeList = EpisodeList(scope, catalog, downloads::episodesWith, ::artwork)

    /** What there is to pick instead of the current video, once asked for with [loadEpisodes]. */
    val episodes: StateFlow<PlayerEpisodes> = episodeList.state

    /** Read by the renderer on the playback thread. */
    @Volatile
    private var subtitleDelayUs: Long = 0L

    private val trackSelection = TrackSelection(context).apply { reset(initialSettings) }
    val assHandler: AssHandler = createAssHandler(initialSettings)
    val exoPlayer: ExoPlayer =
        createExoPlayer(context, okHttpClient, assHandler, trackSelection.selector, initialSettings) { subtitleDelayUs }

    /** What was last asked to play. Everything it needs to know about itself goes with it. */
    private var playback = Playback(Request(videoSlug = ""))
    private var loadJob: Job? = null
    private var streamJob: Job? = null
    private var preferredTracksJob: Job? = null
    private var thumbnailsJob: Job? = null
    private var nextEpisodeJob: Job? = null
    private var noticeJob: Job? = null

    /** A video to play, from [startMs] or, if null, from where the user left it. */
    private data class Request(val videoSlug: String, val downloadId: Long? = null, val startMs: Long? = null)

    /** One video being played, from the request to play it until the next. */
    private class Playback(val request: Request) {
        /** Identifies this playback to the server, which keeps a transcode for each. */
        val clientId: String = UUID.randomUUID().toString()

        /** Known once loaded. */
        var item: PlaybackItem? = null
        var skipper = ChapterSkipper(emptyList())

        /** Whether the player has this video, so what it says is about it. */
        var isActive = false
        var didFallBackToHls = false
        var didApplyPreferredTracks = false
        var didPrepareNext = false
        var userPickedAudio = false
        var userPickedSubtitles = false
        var lastReportedSec: Long? = null
        /** In the past, so the first report goes out as soon as playback is under way. */
        var lastReportNs: Long = System.nanoTime() - REPORT_INTERVAL_NS
    }

    /** Whether the playhead or the buffer is moving, and so worth following. */
    private val isMoving = MutableStateFlow(false)

    private val playerListener = object : Player.Listener {
        // After any other callback, so a seek or a pause shows without waiting for the next poll.
        override fun onEvents(player: Player, events: Player.Events) {
            updatePosition()
            isMoving.value = player.isPlaying || player.isLoading
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying && exoPlayer.currentPosition > 0L) reportProgressNow()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) =
            _state.update { it.copy(playWhenReady = playWhenReady) }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    isEnded = playbackState == Player.STATE_ENDED,
                    isLoading = playbackState == Player.STATE_BUFFERING && it.durationMs <= 0L,
                    durationMs = currentDurationMs(),
                )
            }
            if (playback.isActive && playbackState == Player.STATE_ENDED) {
                reportProgress(percent = 100)
                offerNextEpisode()
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _state.update { it.copy(videoWidth = videoSize.width, videoHeight = videoSize.height) }
            }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) =
            _state.update { it.copy(playbackSpeed = playbackParameters.speed) }

        override fun onTracksChanged(tracks: Tracks) {
            val subtitles = tracks.subtitleTracks(context.resources)
            _state.update {
                it.copy(
                    audioTracks = tracks.audioTracks(context.resources),
                    subtitleTracks = subtitles,
                    subtitlesDisabled = trackSelection.subtitlesDisabled || subtitles.none(SelectableTrack::isSelected),
                )
            }
            if (playback.isActive && !playback.didApplyPreferredTracks && !tracks.isEmpty) {
                playback.didApplyPreferredTracks = true
                preferredTracksJob = scope.launch { applyPreferredTracks() }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (!playback.isActive) return
            Timber.e(error, "ExoPlayer error code=%d quality=%s", error.errorCode, _state.value.currentQuality)
            val canTranscode = playback.item is PlaybackItem.Online && _state.value.currentQuality.isDirectPlay
            if (canTranscode && !playback.didFallBackToHls) {
                playback.didFallBackToHls = true
                showNotice(textOf(R.string.direct_play_unsupported_switched_to_hls_transcoding))
                replaceStream(StreamQualityPreference.HLS_AUTO)
            } else {
                showError(error.localizedMessage?.asText() ?: textOf(R.string.playback_failed, error.errorCodeName))
            }
        }
    }

    private val mediaSession: MediaSession

    init {
        exoPlayer.addListener(playerListener)
        // The id must be unique in the process, and the last player may still be closing.
        mediaSession = MediaSession.Builder(context, exoPlayer).setId("vyoo_session_${UUID.randomUUID()}").build()
        scope.launch {
            settings.settings.collect { updated ->
                // Load a custom subtitle font off the main thread so applying the style hits the cache.
                SubtitleTypefaces.preload(updated.subtitleStyle)
                _state.update { it.copy(settings = updated) }
            }
        }
        scope.launch { _customFonts.value = fontStore.list() }
        scope.launch {
            isMoving.collectLatest { moving ->
                while (moving) {
                    onTick()
                    delay(POLL_INTERVAL_MS)
                }
            }
        }
    }

    // --- loading ---

    /** Plays a video, from its download if there is one. */
    fun load(videoSlug: String, startFromBeginning: Boolean = false, offlineDownloadId: Long? = null) =
        load(Request(videoSlug, offlineDownloadId, startMs = 0L.takeIf { startFromBeginning }))

    /** Loads the video again after an error, where it stopped. */
    fun retry() = load(playback.request.copy(startMs = exoPlayer.currentPosition.takeIf { it > 0L } ?: playback.request.startMs))

    private fun load(request: Request) {
        reportProgressNow()
        listOf(loadJob, streamJob, preferredTracksJob, nextEpisodeJob).forEach { it?.cancel() }
        val playback = Playback(request).also { playback = it }
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        dropThumbnails()
        trackSelection.reset(_state.value.settings)
        resetSubtitleDelay()
        _progress.value = PlaybackProgress()
        _state.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                upNext = null,
                activeSkipPrompt = null,
                hasPrevious = false,
                hasNext = false,
                hasEpisodes = false,
                chapters = emptyList(),
                durationMs = 0L,
            )
        }
        loadJob = scope.launch {
            runSuspendCatching {
                val item = resolve(request)
                playback.item = item
                playback.skipper = ChapterSkipper(item.chapters)
                _state.update {
                    it.copy(
                        title = item.title,
                        subtitle = item.subtitle,
                        isOffline = item is PlaybackItem.Offline,
                        chapters = item.chapters,
                        hasPrevious = item.hasPrevious,
                        hasNext = item.hasNext,
                        hasEpisodes = item.hasEpisodes,
                        durationMs = item.durationMs,
                    )
                }
                val startMs = request.startMs ?: item.resumePositionMs
                when (item) {
                    is PlaybackItem.Offline -> startDownload(item, startMs)
                    is PlaybackItem.Online -> {
                        startStream(item, _state.value.settings.defaultQuality, startMs)
                        loadThumbnails(item)
                    }
                }
            }.onFailure { e ->
                Timber.e(e, "Failed to load video %s", request.videoSlug)
                showError(e.userMessage(R.string.could_not_load_video))
            }
        }
    }

    private suspend fun resolve(request: Request): PlaybackItem {
        val download = if (request.downloadId != null) {
            downloads.findPlayable(request.downloadId)
        } else {
            downloads.findPlayable(request.videoSlug)
        }
        return coroutineScope {
            if (download != null) {
                val next = async { downloads.nextEpisode(download) }
                PlaybackItem.Offline(download, downloads.offlineExtras(download.id), hasNext = next.await() != null)
            } else {
                // The video can play without knowing its tracks and chapters.
                val info = async { runSuspendCatching { videos.info(request.videoSlug) }.getOrNull() }
                PlaybackItem.Online(request.videoSlug, videos.video(request.videoSlug), info.await())
            }
        }
    }

    private fun startDownload(item: PlaybackItem.Offline, startMs: Long) {
        val subtitles = item.extras.subtitles.mapIndexed { index, it -> it.toConfiguration(id = "offline-sub-$index") }
        _state.update { it.copy(currentQuality = StreamQualityPreference.ORIGINAL) }
        start(
            item.toMediaItem(context.resources, Uri.fromFile(File(item.download.filePath)), subtitles),
            startMs,
            item.extras.fonts,
        )
    }

    private suspend fun startStream(item: PlaybackItem.Online, quality: StreamQualityPreference, startMs: Long) {
        val isDirect = quality.isDirectPlay
        // The original file brings its own subtitles, so only those stored outside of it are added.
        // Transcoded streams carry none.
        val tracks = item.info?.subtitles.orEmpty().filter { !it.link.isNullOrBlank() && (!isDirect || it.isExternal) }
        val subtitles = tracks.mapIndexed { index, track ->
            track.toConfiguration(
                context.resources,
                id = "vyoo-sub-${track.index ?: index}",
                url = videos.resolveUrl(track.link.orEmpty()),
            )
        }
        // The same goes for the fonts of ASS subtitles.
        val needsFonts = !isDirect || tracks.any { it.isAssOrSsa }
        val fonts = if (needsFonts) subtitleFonts.load(item.info?.fonts.orEmpty()) else emptyList()

        val mediaItem = if (isDirect) {
            item.toMediaItem(context.resources, videos.directPlayUrl(item.videoSlug, playback.clientId).toUri(), subtitles)
        } else {
            val url = videos.hlsMasterUrl(item.videoSlug, playback.clientId)
            item.toMediaItem(context.resources, url.toUri(), subtitles, MimeTypes.APPLICATION_M3U8)
        }
        _state.update { it.copy(currentQuality = quality, isLoading = true, errorMessage = null) }
        trackSelection.limitHeight(quality.maxHeight)
        start(mediaItem, startMs, fonts)
    }

    private fun start(mediaItem: MediaItem, startMs: Long, fonts: List<Pair<String, ByteArray>>) {
        preferredTracksJob?.cancel()
        // Events about the media being replaced are still delivered while this one is set.
        playback.isActive = false
        playback.didApplyPreferredTracks = false
        // What was picked on the stream being replaced is remembered by now, and applied to this one.
        playback.userPickedAudio = false
        playback.userPickedSubtitles = false
        trackSelection.reset(_state.value.settings)
        exoPlayer.setMediaItem(mediaItem, startMs)
        playback.isActive = true
        // AssHandler forgets its fonts on setMediaItem, and needs them before prepare.
        fonts.forEach { (name, bytes) ->
            runCatching { assHandler.addFont(name, bytes) }.onFailure { Timber.w(it, "Failed to add font %s", name) }
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    /** Changes the stream of the current video, keeping its position. */
    private fun replaceStream(quality: StreamQualityPreference) {
        val item = playback.item as? PlaybackItem.Online ?: return
        val positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        streamJob?.cancel()
        streamJob = scope.launch {
            runSuspendCatching { startStream(item, quality, positionMs) }
                .onFailure { showError(it.userMessage(R.string.could_not_switch_streams)) }
        }
    }

    private fun loadThumbnails(item: PlaybackItem.Online) {
        thumbnailsJob = scope.launch {
            runSuspendCatching { SeekThumbnails.load(videos, item.videoSlug) }
                .onSuccess { _thumbnails.value = it }
                .onFailure { Timber.i(it, "No seek thumbnails for %s", item.videoSlug) }
        }
    }

    private fun dropThumbnails() {
        thumbnailsJob?.cancel()
        _thumbnails.value?.let { old -> appScope.launch { old.close() } }
        _thumbnails.value = null
    }

    // --- playback controls ---

    fun togglePlayPause() = if (_state.value.showsPause) pause() else play()

    /** Plays on. Once the video has ended, that is the next one if it is being offered, or this one again. */
    fun play() {
        if (_state.value.upNext != null) return playNextEpisode()
        if (_state.value.isEnded) seekTo(0L)
        exoPlayer.play()
    }

    fun pause() = exoPlayer.pause()

    fun seekTo(positionMs: Long) {
        val durationMs = currentDurationMs()
        val target = positionMs.coerceIn(0L, if (durationMs > 0L) durationMs else Long.MAX_VALUE)
        // Going back into the video turns down the next one.
        if (_state.value.upNext != null) cancelUpNext()
        exoPlayer.seekTo(target)
        _progress.update { it.copy(positionMs = target) }
    }

    fun seekBy(deltaMs: Long) = seekTo(exoPlayer.currentPosition + deltaMs)

    fun setPlaybackSpeed(speed: Float) = exoPlayer.setPlaybackSpeed(roundSpeed(speed))

    /** Speeds up or slows down by the step in the settings. */
    fun stepPlaybackSpeed(direction: Int) =
        setPlaybackSpeed(_state.value.playbackSpeed + direction * _state.value.settings.speedStep)

    fun cycleAspectMode() {
        val modes = VideoAspectMode.entries
        val next = modes[(_state.value.aspectMode.ordinal + 1) % modes.size]
        _state.update { it.copy(aspectMode = next) }
        showNotice(textOf(R.string.aspect_ratio_notice, textOf(next.label)))
    }

    fun selectQuality(quality: StreamQualityPreference) {
        val current = _state.value.currentQuality
        if (!playback.isActive || playback.item !is PlaybackItem.Online) return
        // Picking again drops a switch still being prepared, also when going back to what is playing.
        streamJob?.cancel()
        if (current == quality) return
        if (current.isDirectPlay || quality.isDirectPlay) {
            replaceStream(quality)
        } else {
            // Every HLS quality is a variant of the same stream.
            trackSelection.limitHeight(quality.maxHeight)
            _state.update { it.copy(currentQuality = quality) }
            showNotice(textOf(R.string.quality_notice, textOf(quality.label)))
        }
    }

    // --- subtitles and audio ---

    fun adjustSubtitleDelay(deltaMs: Long) = setSubtitleDelayMs(_state.value.subtitleDelayMs + deltaMs)

    fun setSubtitleDelayMs(delayMs: Long) {
        val delay = delayMs.coerceIn(-MAX_SUBTITLE_DELAY_MS, MAX_SUBTITLE_DELAY_MS)
        subtitleDelayUs = delay * 1000L
        _state.update { it.copy(subtitleDelayMs = delay) }
    }

    fun resetSubtitleDelay() = setSubtitleDelayMs(0L)

    /** Saves another look for text subtitles, here and everywhere else. */
    fun updateSubtitleStyle(transform: (SubtitleStyleSettings) -> SubtitleStyleSettings) {
        scope.launch { settings.updateSubtitleStyle(transform) }
    }

    /** Plays an audio track, here and on the show's other episodes. */
    fun selectAudioTrack(track: SelectableTrack) {
        val item = playback.item ?: return
        val label = exoPlayer.currentTracks.formatOf(track)?.label
        val trackId = rememberedTrackId(track)
        playback.userPickedAudio = true
        trackSelection.selectAudio(exoPlayer.currentTracks, track)
        appScope.launch(start = CoroutineStart.UNDISPATCHED) {
            trackPreferences.update(serverIdOf(item), item.trackPreferenceKey) {
                it.copy(
                    preferredAudioLanguage = track.language,
                    preferredAudioLabel = label,
                    preferredAudioVideoSlug = item.videoSlug,
                    preferredAudioTrackId = trackId,
                )
            }
        }
    }

    /** Shows a subtitle track, or none for null, here and on the show's other episodes. */
    fun selectSubtitleTrack(track: SelectableTrack?) {
        val item = playback.item ?: return
        val label = track?.let { exoPlayer.currentTracks.formatOf(it) }?.label
        playback.userPickedSubtitles = true
        trackSelection.selectSubtitles(exoPlayer.currentTracks, track)
        appScope.launch(start = CoroutineStart.UNDISPATCHED) {
            trackPreferences.update(serverIdOf(item), item.trackPreferenceKey) {
                it.copy(
                    preferredSubtitleLanguage = track?.language,
                    preferredSubtitleLabel = label,
                    subtitlesDisabled = track == null,
                )
            }
        }
    }

    private suspend fun applyPreferredTracks() {
        val playback = playback
        val item = playback.item ?: return
        val remembered = trackPreferences.get(serverIdOf(item), item.trackPreferenceKey)
        val settings = _state.value.settings
        // The user may have picked a track while this was being read.
        if (!playback.userPickedAudio) {
            trackSelection.applyPreferredAudio(
                tracks = exoPlayer.currentTracks,
                remembered = remembered,
                sameVideoTrackId = remembered?.preferredAudioTrackId
                    ?.takeIf { remembered.preferredAudioVideoSlug == item.videoSlug && it.startsWith(streamPrefix()) }
                    ?.removePrefix(streamPrefix()),
                settings = settings,
                originalLanguage = item.originalLanguage,
            )
        }
        if (!playback.userPickedSubtitles) {
            trackSelection.applyPreferredSubtitles(exoPlayer.currentTracks, remembered, settings)
        }
    }

    /** Track ids only mean something within the same kind of stream: the file or its transcode. */
    private fun rememberedTrackId(track: SelectableTrack): String = streamPrefix() + track.id

    private fun streamPrefix(): String = "${_state.value.currentQuality.isDirectPlay}:"

    private fun serverIdOf(item: PlaybackItem): Long =
        (item as? PlaybackItem.Offline)?.download?.serverId ?: sessions.current.serverId

    // --- chapters ---

    fun triggerSkipPrompt() {
        val prompt = _state.value.activeSkipPrompt ?: return
        dismissSkipPrompt()
        skip(prompt)
    }

    private fun dismissSkipPrompt() {
        _state.value.activeSkipPrompt?.let(playback.skipper::dismiss)
        _state.update { it.copy(activeSkipPrompt = null) }
    }

    private fun skip(prompt: SkipPrompt) {
        if (prompt.advancesToNextEpisode) playNextEpisode() else seekTo(prompt.targetPositionMs)
    }

    private fun evaluateChapters(positionMs: Long, durationMs: Long) {
        val state = _state.value
        val decision = playback.skipper.decide(positionMs, durationMs, state.hasNext, state.settings::skipBehaviorFor)
        _state.update { it.copy(activeSkipPrompt = (decision as? ChapterSkipper.Decision.Offer)?.prompt) }
        if (decision is ChapterSkipper.Decision.Skip) {
            val skipped = textOf(decision.chapter.skippedNotice)
            showNotice(if (decision.prompt.advancesToNextEpisode) textOf(R.string.skipped_to_next_episode, skipped) else skipped)
            skip(decision.prompt)
        }
    }

    // --- episodes ---

    private class NextEpisode(val request: Request, val title: UiText, val subtitle: UiText?, val thumbnail: Any?)

    private fun artwork() = Artwork(sessions.current.baseUrl, _state.value.settings.preferOriginalArtwork)

    /** Loads [episodes], or refreshes how much of each was watched. */
    fun loadEpisodes() {
        playback.item?.let(episodeList::load)
    }

    fun selectSeason(seasonNumber: Int) {
        playback.item?.let { episodeList.selectSeason(it, seasonNumber) }
    }

    /** Plays another episode from where the user left it. */
    fun playEpisode(episode: PlayerEpisode) {
        if (!episode.isCurrent) load(Request(episode.videoSlug, episode.downloadId))
    }

    private suspend fun findNextEpisode(): NextEpisode? = when (val item = playback.item) {
        // Looked up now: another episode may have finished downloading since this one started.
        is PlaybackItem.Offline -> downloads.nextEpisode(item.download)?.let {
            NextEpisode(Request(it.videoSlug, it.id, startMs = 0L), it.title.asText(), it.subtitle?.asText(), it.artworkFile)
        }
        is PlaybackItem.Online -> item.video.next?.let { next ->
            next.video?.let { slug ->
                NextEpisode(
                    Request(slug, startMs = 0L),
                    title = next.entry?.displayTitle() ?: textOf(R.string.next_episode),
                    subtitle = next.entry?.let { entry ->
                        listOfNotNull(entry.displayCode(), formatRuntimeMinutes(entry.runtime)).joinText(", ")
                    },
                    thumbnail = next.entry?.let { artwork().thumbnail(it) },
                )
            }
        }
        null -> null
    }

    fun playPreviousEpisode() {
        val slug = (playback.item as? PlaybackItem.Online)?.video?.previous?.video ?: return
        load(slug, startFromBeginning = true)
    }

    fun playNextEpisode() {
        nextEpisodeJob?.cancel()
        nextEpisodeJob = scope.launch { findNextEpisode()?.let { load(it.request) } }
    }

    /** Announces the next episode and, with autoplay on, starts it after a countdown. */
    private fun offerNextEpisode() {
        nextEpisodeJob?.cancel()
        nextEpisodeJob = scope.launch {
            val next = findNextEpisode() ?: return@launch
            if (!_state.value.settings.autoplayNextEpisode) {
                _state.update { it.copy(upNext = UpNextState(next.title, next.subtitle, secondsRemaining = null, next.thumbnail)) }
                return@launch
            }
            for (seconds in AUTOPLAY_COUNTDOWN_SECONDS downTo 1) {
                // Full with the last second, not after it.
                val fraction = (AUTOPLAY_COUNTDOWN_SECONDS - seconds + 1f) / AUTOPLAY_COUNTDOWN_SECONDS
                _state.update { it.copy(upNext = UpNextState(next.title, next.subtitle, seconds, next.thumbnail, fraction)) }
                delay(1_000L)
            }
            load(next.request)
        }
    }

    fun cancelUpNext() {
        nextEpisodeJob?.cancel()
        _state.update { it.copy(upNext = null) }
    }

    private fun prepareNextEpisode() {
        if (playback.didPrepareNext) return
        val slug = (playback.item as? PlaybackItem.Online)?.video?.next?.video ?: return
        playback.didPrepareNext = true
        scope.launch {
            runSuspendCatching { videos.prepare(slug) }
                .onFailure { Timber.d(it, "Could not prepare next episode %s", slug) }
        }
    }

    // --- progress ---

    private fun updatePosition() {
        _progress.value = PlaybackProgress(
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
            bufferedMs = exoPlayer.bufferedPosition.coerceAtLeast(0L),
        )
        _state.update { it.copy(durationMs = currentDurationMs()) }
    }

    /** What following the playhead comes down to, every [POLL_INTERVAL_MS] while it moves. */
    private fun onTick() {
        updatePosition()
        if (!exoPlayer.isPlaying) return
        val positionMs = _progress.value.positionMs
        val durationMs = _state.value.durationMs
        evaluateChapters(positionMs, durationMs)
        if (durationMs > 0L && durationMs - positionMs <= PREPARE_NEXT_BEFORE_END_MS) prepareNextEpisode()
        val sinceLastReportNs = System.nanoTime() - playback.lastReportNs
        if (sinceLastReportNs >= REPORT_INTERVAL_NS && positionMs > MIN_REPORTED_MS) reportProgressNow(isOngoing = true)
    }

    /** Reports the position, unless it is about the one last reported. [isOngoing]: playback goes on from here. */
    fun reportProgressNow(isOngoing: Boolean = false) {
        val lastSec = playback.lastReportedSec
        if (lastSec == null || abs(exoPlayer.currentPosition / 1000L - lastSec) >= 2L) reportProgress(isOngoing = isOngoing)
    }

    private fun reportProgress(percent: Int? = null, isOngoing: Boolean = false) {
        val item = playback.item?.takeIf { playback.isActive } ?: return
        val entryId = item.entryId ?: return
        val positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        val durationMs = currentDurationMs()
        if (durationMs <= 0L && percent == null) return

        val history = HistoryItem(
            entry = entryId,
            videoId = item.videoId,
            percent = percent ?: (positionMs * 100 / durationMs).toInt().coerceIn(0, 100),
            time = positionMs / 1000L,
        )
        playback.lastReportedSec = history.time
        playback.lastReportNs = System.nanoTime()
        // App scope, not the player's: the last report is made while the player is being released,
        // and it must still reach the server or the offline queue after this scope is gone.
        val download: DownloadEntity? = (item as? PlaybackItem.Offline)?.download
        appScope.launch { progressRepository.report(history, download, isOngoing) }
    }

    /** The duration the player reads from the media or, until it does, the one the server gave. */
    private fun currentDurationMs(): Long = exoPlayer.duration.takeIf { it > 0L } ?: _state.value.durationMs

    // --- messages ---

    private fun showError(message: UiText) =
        _state.update { it.copy(isLoading = false, isBuffering = false, errorMessage = message) }

    private fun showNotice(message: UiText) {
        noticeJob?.cancel()
        noticeJob = scope.launch {
            _state.update { it.copy(noticeMessage = message) }
            delay(NOTICE_MS)
            _state.update { it.copy(noticeMessage = null) }
        }
    }

    /** Reports where playback was left and frees the player. Nothing else may be called after. */
    fun release() {
        reportProgressNow()
        scope.cancel()
        dropThumbnails()
        exoPlayer.removeListener(playerListener)
        mediaSession.release()
        assHandler.release()
        exoPlayer.release()
    }

    @AssistedFactory
    fun interface Factory {
        fun create(initialSettings: AppSettings): VyooPlayerController
    }

    private companion object {
        const val AUTOPLAY_COUNTDOWN_SECONDS = 8
        const val POLL_INTERVAL_MS = 500L
        const val PREPARE_NEXT_BEFORE_END_MS = 180_000L
        const val REPORT_INTERVAL_NS = 10_000_000_000L
        const val MIN_REPORTED_MS = 2_000L
        const val NOTICE_MS = 3_000L
    }
}
