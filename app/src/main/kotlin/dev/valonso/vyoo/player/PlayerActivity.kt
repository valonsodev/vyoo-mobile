package dev.valonso.vyoo.player

import android.app.PictureInPictureParams
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.core.pip.VideoPlaybackPictureInPicture
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import dev.valonso.vyoo.VyooApp
import dev.valonso.vyoo.player.ui.PlayerScreen
import dev.valonso.vyoo.subtitles.SubtitleTypefaces
import dev.valonso.vyoo.ui.theme.EXTRA_FORCE_TV
import dev.valonso.vyoo.ui.theme.VyooTheme
import dev.valonso.vyoo.ui.theme.detectIsTv
import dev.valonso.vyoo.ui.theme.forcedTv
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Plays a video full screen or, on phones, in a picture-in-picture window. */
class PlayerActivity : ComponentActivity() {
    private val graph by lazy { (application as VyooApp).graph }
    private val isTv by lazy { forcedTv(intent) ?: detectIsTv(this) }
    private val supportsPip by lazy { !isTv && packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) }

    /** Follows the video, and enters picture-in-picture by itself on leaving the app if it may. Null without support. */
    private val pip by lazy { if (supportsPip) VideoPlaybackPictureInPicture(this, Dispatchers.Default.asExecutor()) else null }

    private var controller by mutableStateOf<VyooPlayerController?>(null)
    private var isInPip by mutableStateOf(false)
    private var controlsLocked by mutableStateOf(false)
    private var orientationBeforeLock = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUpWindow()
        lifecycleScope.launch {
            val settings = graph.settings.current()
            // Read a custom subtitle font on IO before the player's view asks for it on the main thread.
            SubtitleTypefaces.preload(settings.subtitleStyle)
            val player = lifecycle.withResumed {
                graph.playerControllerFactory.create(settings).also {
                    controller = it
                    it.load(intent)
                }
            }
            launch { keepScreenOnWhilePlaying(player) }
            launch { followInPip(player) }
        }
        setContent {
            VyooTheme(isTv = isTv) {
                val player = controller
                if (player == null) {
                    Box(Modifier.fillMaxSize().background(ComposeColor.Black), Alignment.Center) { CircularProgressIndicator() }
                } else {
                    PlayerScreen(
                        controller = player,
                        isTv = isTv,
                        isInPipMode = isInPip,
                        controlsLocked = controlsLocked,
                        onToggleLock = ::lockControls,
                        onToggleOrientation = ::toggleOrientation,
                        onEnterPip = ::enterPip,
                        onVideoView = { pip?.setPlayerView(it)?.commit() },
                        onExit = ::finish,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        controller?.load(intent)
    }

    override fun onPause() {
        super.onPause()
        if (!isInPictureInPictureMode) {
            controller?.reportProgressNow()
            controller?.pause()
        }
    }

    override fun onStop() {
        super.onStop()
        // The picture-in-picture window was closed.
        if (isInPictureInPictureMode) controller?.pause()
    }

    override fun onDestroy() {
        pip?.close()
        controller?.release()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !isInPictureInPictureMode) hideSystemBars()
    }

    // --- window ---

    private fun setUpWindow() {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private suspend fun keepScreenOnWhilePlaying(player: VyooPlayerController) =
        player.state.map { it.isPlaying || (it.isBuffering && it.playWhenReady) }.distinctUntilChanged().collect { isOn ->
            if (isOn) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }

    private fun lockControls(locked: Boolean) {
        controlsLocked = locked
        if (isTv) return
        if (locked) {
            orientationBeforeLock = requestedOrientation
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        } else {
            requestedOrientation = orientationBeforeLock
        }
    }

    /** Turns the video sideways, or back: to following the device if it was turned from here. */
    private fun toggleOrientation() {
        if (isTv) return
        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        requestedOrientation = when {
            !isLandscape -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE ->
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            else -> ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        }
    }

    // --- picture in picture ---

    /** Keeps the system up to date with the shape of the video, and with whether leaving should shrink it. */
    private suspend fun followInPip(player: VyooPlayerController) {
        val pip = pip ?: return
        combine(player.state, snapshotFlow { controlsLocked }) { state, locked ->
            val isWanted = state.isPlaying && state.settings.pipAutoEnter && !locked
            Triple(state.videoWidth, state.videoHeight, isWanted)
        }.distinctUntilChanged().collect { (width, height, isWanted) ->
            // Shapes that Android doesn't take for the window are brought within its limits.
            pip.setAspectRatio(if (width > 0 && height > 0) Rational(width, height) else Rational(16, 9))
            pip.setEnabled(isWanted)
            pip.commit()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPip = isInPictureInPictureMode
        if (!isInPictureInPictureMode) hideSystemBars()
    }

    private fun enterPip() {
        // With what followInPip has set. Refused when the user turned it off for the app.
        if (supportsPip) runCatching { enterPictureInPictureMode(PictureInPictureParams.Builder().build()) }
    }

    private fun VyooPlayerController.load(intent: Intent) = load(
        videoSlug = intent.getStringExtra(EXTRA_VIDEO_SLUG).orEmpty(),
        startFromBeginning = intent.getBooleanExtra(EXTRA_START_FROM_BEGINNING, false),
        offlineDownloadId = intent.getLongExtra(EXTRA_OFFLINE_DOWNLOAD_ID, 0L).takeIf { it > 0L },
    )

    companion object {
        private const val EXTRA_VIDEO_SLUG = "video_slug"
        private const val EXTRA_START_FROM_BEGINNING = "start_from_beginning"
        private const val EXTRA_OFFLINE_DOWNLOAD_ID = "offline_download_id"

        fun createIntent(
            context: Context,
            videoSlug: String,
            startFromBeginning: Boolean = false,
            offlineDownloadId: Long? = null,
            forceTv: Boolean? = null,
        ): Intent = Intent(context, PlayerActivity::class.java)
            .putExtra(EXTRA_VIDEO_SLUG, videoSlug)
            .putExtra(EXTRA_START_FROM_BEGINNING, startFromBeginning)
            .apply {
                offlineDownloadId?.let { putExtra(EXTRA_OFFLINE_DOWNLOAD_ID, it) }
                forceTv?.let { putExtra(EXTRA_FORCE_TV, it) }
            }
    }
}
