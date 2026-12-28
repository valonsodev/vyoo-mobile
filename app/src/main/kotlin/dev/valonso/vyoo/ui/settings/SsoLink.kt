package dev.valonso.vyoo.ui.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.browser.auth.AuthTabIntent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.core.net.toUri
import dev.valonso.vyoo.VyooApp
import dev.valonso.vyoo.MainActivity
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** Addresses SSO providers' pages led back to, from browsers that open them like any other link. */
@SingleIn(AppScope::class)
@Inject
class SsoRedirects {
    private val channel = Channel<Uri>(Channel.CONFLATED)
    val uris: Flow<Uri> = channel.receiveAsFlow()

    fun add(uri: Uri) {
        channel.trySend(uri)
    }

    companion object {
        /** Kyoo's servers allow this scheme by default, for the official app. */
        const val SCHEME = "kyoo"
        const val URL = "$SCHEME://oidc-link"
    }
}

/**
 * Opens each of [pages] in a browser tab over the app. Browsers with Auth Tab give the address it
 * ends at to [onRedirect]; the others open it as a link, which [SsoRedirectActivity] takes.
 */
@Composable
internal fun SsoPages(pages: Flow<String>, onRedirect: (Uri) -> Unit, onNoBrowser: () -> Unit) {
    val redirected by rememberUpdatedState(onRedirect)
    val browserMissing by rememberUpdatedState(onNoBrowser)
    val launcher = rememberLauncherForActivityResult(AuthTabIntent.AuthenticateUserResultContract()) { result ->
        result.resultUri?.let { redirected(it) }
    }
    LaunchedEffect(pages, launcher) {
        pages.collect { page ->
            try {
                AuthTabIntent.Builder().build().launch(launcher, page.toUri(), SsoRedirects.SCHEME)
            } catch (_: ActivityNotFoundException) {
                browserMissing()
            }
        }
    }
}

/** Receives [SsoRedirects.URL] and goes back to the app, closing the browser tab over it. */
class SsoRedirectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intent.data?.let { (application as VyooApp).graph.ssoRedirects.add(it) }
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }
}
