package dev.valonso.vyoo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.valonso.vyoo.data.api.Artwork
import dev.valonso.vyoo.di.LocalAppGraph
import dev.valonso.vyoo.player.PlayerActivity
import dev.valonso.vyoo.ui.AppViewModel
import dev.valonso.vyoo.ui.LocalArtwork
import dev.valonso.vyoo.ui.navigation.VyooNavHost
import dev.valonso.vyoo.ui.theme.VyooTheme
import dev.valonso.vyoo.ui.theme.detectIsTv
import dev.valonso.vyoo.ui.theme.forcedTv

class MainActivity : ComponentActivity() {
    private val graph by lazy { (application as VyooApp).graph }
    private val appViewModel: AppViewModel by viewModels { viewModelFactory { initializer { graph.appViewModel() } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // There is nothing to show before knowing whether there is a server, and which.
        splash.setKeepOnScreenCondition { !appViewModel.state.value.isInitialized }
        val forceTv = forcedTv(intent)
        setContent {
            CompositionLocalProvider(LocalAppGraph provides graph) { VyooRoot(appViewModel, forceTv) }
        }
    }
}

/** [forceTv] shows the TV interface, or the phone one, whatever the device is. */
@Composable
private fun VyooRoot(appViewModel: AppViewModel, forceTv: Boolean?) {
    val root by appViewModel.state.collectAsStateWithLifecycle()
    if (!root.isInitialized) return
    val context = LocalContext.current

    VyooTheme(
        themeMode = root.themeMode,
        dynamicColor = root.dynamicColor,
        isTv = forceTv ?: remember(context) { detectIsTv(context) },
    ) {
        val artwork = Artwork(root.activeServer?.baseUrl.orEmpty(), root.preferOriginalArtwork)
        CompositionLocalProvider(LocalArtwork provides artwork) {
            VyooNavHost(root, appViewModel) { videoSlug, startFromBeginning, offlineDownloadId ->
                context.startActivity(
                    PlayerActivity.createIntent(context, videoSlug, startFromBeginning, offlineDownloadId, forceTv),
                )
            }
        }
    }
}
