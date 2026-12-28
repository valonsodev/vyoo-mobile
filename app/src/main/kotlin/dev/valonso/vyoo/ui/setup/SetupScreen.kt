package dev.valonso.vyoo.ui.setup

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.valonso.vyoo.R
import dev.valonso.vyoo.data.api.KyooUrl
import dev.valonso.vyoo.di.graphViewModel
import dev.valonso.vyoo.ui.components.AdaptiveActionButton
import dev.valonso.vyoo.ui.components.AdaptiveChip
import dev.valonso.vyoo.ui.components.AdaptiveFocusCard
import dev.valonso.vyoo.ui.components.AdaptiveIconCircleButton
import dev.valonso.vyoo.ui.components.PasswordField
import dev.valonso.vyoo.ui.theme.VyooColors
import dev.valonso.vyoo.ui.theme.LocalIsTv
import dev.valonso.vyoo.util.formatDurationSeconds
import kotlinx.coroutines.delay

@Composable
fun SetupScreen(
    allowCancel: Boolean,
    onCompleted: () -> Unit,
    onCancel: () -> Unit,
    viewModel: SetupViewModel = graphViewModel { setupViewModel() },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isTv = LocalIsTv.current

    LaunchedEffect(state.completed) {
        if (state.completed) onCompleted()
    }
    val onBack: (() -> Unit)? = when (state.stage) {
        SetupStage.SERVER_ADDRESS -> onCancel.takeIf { allowCancel }
        SetupStage.AUTHENTICATE -> viewModel::backToServerAddress
        SetupStage.DEVICE_CODE -> viewModel::backToAuthenticate
    }
    // On the first step, Back is the app's: it leaves the page, or the app if there is no other.
    BackHandler(enabled = state.stage != SetupStage.SERVER_ADDRESS) { onBack?.invoke() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        MaterialTheme.colorScheme.background,
                    ),
                ),
            )
            .statusBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = if (isTv) 620.dp else 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            SetupHeader(
                subtitle = when (state.stage) {
                    SetupStage.SERVER_ADDRESS -> "Connect to your self-hosted media server"
                    SetupStage.AUTHENTICATE -> state.normalizedUrl
                    SetupStage.DEVICE_CODE -> "Approve sign-in from another device"
                },
                onBack = onBack,
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    when (state.stage) {
                        SetupStage.SERVER_ADDRESS -> ServerAddressForm(
                            state = state,
                            onEdit = viewModel::edit,
                            onConnect = viewModel::probeServer,
                        )
                        SetupStage.AUTHENTICATE -> AuthenticateForm(
                            state = state,
                            onEdit = viewModel::edit,
                            onSubmitCredentials = { viewModel.submitCredentials(isTv) },
                            onStartDeviceCode = { viewModel.startDeviceCodeLogin(isTv) },
                            onGuestSignIn = viewModel::signInAsGuest,
                        )
                        SetupStage.DEVICE_CODE -> DeviceCodePanel(
                            serverUrl = state.normalizedUrl,
                            code = state.deviceLogin?.formattedUserCode(),
                            secondsLeft = state.deviceSecondsLeft,
                            onRequestNewCode = { viewModel.startDeviceCodeLogin(isTv) },
                            onUsePassword = viewModel::backToAuthenticate,
                        )
                    }
                    state.errorMessage?.takeIf { it.isNotBlank() }?.let { SetupError(it) }
                }
            }
        }
    }
}

@Composable
private fun SetupHeader(subtitle: String, onBack: (() -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (onBack != null) {
            AdaptiveIconCircleButton(
                icon = R.drawable.ic_arrow_back,
                contentDescription = "Back",
                onClick = onBack,
            )
        }
        Column {
            Text(
                text = "Vyoo",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SetupError(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
            .padding(12.dp),
    )
}

@Composable
private fun ServerAddressForm(
    state: SetupUiState,
    onEdit: ((SetupUiState) -> SetupUiState) -> Unit,
    onConnect: () -> Unit,
) {
    val urlFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { urlFocus.requestFocus() } }

    Text(
        text = "Server address",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )

    OutlinedTextField(
        value = state.serverUrlInput,
        onValueChange = { url -> onEdit { it.copy(serverUrlInput = url) } },
        label = { Text("Kyoo URL") },
        placeholder = { Text("https://kyoo.example.com or 192.168.1.10:8901") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onConnect() }),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(urlFocus),
    )

    OutlinedTextField(
        value = state.serverNameInput,
        onValueChange = { name -> onEdit { it.copy(serverNameInput = name) } },
        label = { Text("Display name (optional)") },
        placeholder = { Text("Home Theater") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )

    AdaptiveChip(
        label = if (state.showAdvancedHeaders) {
            "Hide custom headers"
        } else {
            "Custom HTTP headers (e.g. Cloudflare Access)"
        },
        selected = state.showAdvancedHeaders,
        onClick = { onEdit { it.copy(showAdvancedHeaders = !it.showAdvancedHeaders) } },
    )

    if (state.showAdvancedHeaders) {
        OutlinedTextField(
            value = state.customHeadersInput,
            onValueChange = { headers -> onEdit { it.copy(customHeadersInput = headers) } },
            label = { Text("Headers (Name: Value per line)") },
            placeholder = { Text("CF-Access-Client-Id: ...\nCF-Access-Client-Secret: ...") },
            minLines = 3,
            maxLines = 5,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.isBusy) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
            Spacer(Modifier.size(12.dp))
        }
        AdaptiveActionButton(
            text = "Connect",
            icon = R.drawable.ic_dns,
            enabled = !state.isBusy && state.serverUrlInput.isNotBlank(),
            onClick = onConnect,
        )
    }
}

@Composable
private fun AuthenticateForm(
    state: SetupUiState,
    onEdit: ((SetupUiState) -> SetupUiState) -> Unit,
    onSubmitCredentials: () -> Unit,
    onStartDeviceCode: () -> Unit,
    onGuestSignIn: () -> Unit,
) {
    // Typing a password on a TV is a chore, and accounts that use SSO may not have one.
    val preferDeviceCode = LocalIsTv.current || state.serverInfo?.oidc?.isNotEmpty() == true
    val primaryFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { primaryFocus.requestFocus() } }

    if (preferDeviceCode) {
        QuickSignIn(
            enabled = !state.isBusy,
            onStart = onStartDeviceCode,
            buttonModifier = Modifier.focusRequester(primaryFocus),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
    CredentialFields(
        state = state,
        onEdit = onEdit,
        onSubmit = onSubmitCredentials,
        loginModifier = if (preferDeviceCode) Modifier else Modifier.focusRequester(primaryFocus),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AdaptiveActionButton(
            text = if (state.registerMode) "Create account" else "Sign in",
            primary = !preferDeviceCode,
            enabled = !state.isBusy,
            onClick = onSubmitCredentials,
        )
        if (!preferDeviceCode) {
            AdaptiveActionButton(
                text = "Use device code",
                icon = R.drawable.ic_tv,
                primary = false,
                enabled = !state.isBusy,
                onClick = onStartDeviceCode,
            )
        }
        if (state.isBusy) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.serverInfo?.allowGuests == true) {
            AdaptiveChip(label = "Continue as guest", selected = false, onClick = onGuestSignIn)
        }
        if (state.serverInfo?.allowRegister == true) {
            AdaptiveChip(
                label = if (state.registerMode) "Have an account? Sign in" else "Create account",
                selected = false,
                onClick = { onEdit { it.copy(registerMode = !it.registerMode) } },
            )
        }
    }
}

@Composable
private fun QuickSignIn(enabled: Boolean, onStart: () -> Unit, buttonModifier: Modifier) {
    Text(
        text = "Quick sign-in",
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = if (LocalIsTv.current) {
            "Sign in without typing your password on TV — approve an 8-letter code from your phone or browser."
        } else {
            "This server supports SSO/OIDC. Approve a device code from a signed-in browser or Kyoo app."
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    AdaptiveActionButton(
        text = "Sign in with code",
        icon = R.drawable.ic_tv,
        enabled = enabled,
        onClick = onStart,
        modifier = buttonModifier.fillMaxWidth(),
    )
}

@Composable
private fun CredentialFields(
    state: SetupUiState,
    onEdit: ((SetupUiState) -> SetupUiState) -> Unit,
    onSubmit: () -> Unit,
    loginModifier: Modifier,
) {
    Text(
        text = if (state.registerMode) "Create an account" else "Sign in with password",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )

    if (state.registerMode) {
        OutlinedTextField(
            value = state.emailInput,
            onValueChange = { email -> onEdit { it.copy(emailInput = email) } },
            label = { Text("Email") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
    }

    OutlinedTextField(
        value = state.loginInput,
        onValueChange = { login -> onEdit { it.copy(loginInput = login) } },
        label = { Text(if (state.registerMode) "Username" else "Username or email") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        modifier = loginModifier.fillMaxWidth(),
    )

    PasswordField(
        initialValue = state.passwordInput,
        onChange = { password -> onEdit { it.copy(passwordInput = password) } },
        label = "Password",
        onDone = onSubmit,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun DeviceCodePanel(
    serverUrl: String,
    code: String?,
    secondsLeft: Long,
    onRequestNewCode: () -> Unit,
    onUsePassword: () -> Unit,
) {
    val context = LocalContext.current
    var copied by remember(code) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_500L)
            copied = false
        }
    }
    val copyCode = {
        if (!code.isNullOrBlank()) {
            context.getSystemService(ClipboardManager::class.java)
                ?.setPrimaryClip(ClipData.newPlainText("Vyoo device code", code))
            copied = true
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "Open $serverUrl/settings under Login a TV " +
                "(or Vyoo Settings → Sign in a TV on another device) and enter:",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        DeviceCodeCard(code, copied, onClick = copyCode)
        if (!LocalIsTv.current && !code.isNullOrBlank()) {
            AdaptiveActionButton(
                text = "Copy code & open approval page",
                primary = false,
                onClick = {
                    copyCode()
                    val approvalPage = KyooUrl.resolve(serverUrl, "/settings#:~:text=Login%20a%20TV")
                    // Fails when there is no browser.
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, approvalPage.toUri())) }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (secondsLeft > 0L) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = VyooColors.Accent,
                )
                Text(
                    text = "Waiting for approval  ${formatDurationSeconds(secondsLeft)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            AdaptiveActionButton(text = "Request new code", onClick = onRequestNewCode)
        }
        Spacer(Modifier.height(4.dp))
        val passwordFocus = remember { FocusRequester() }
        // The button that led here is gone, and TV focus with it.
        if (LocalIsTv.current) {
            LaunchedEffect(Unit) {
                withFrameNanos { }
                runCatching { passwordFocus.requestFocus() }
            }
        }
        AdaptiveChip(
            label = "Sign in with password instead",
            selected = false,
            onClick = onUsePassword,
            modifier = Modifier.focusRequester(passwordFocus),
        )
    }
}

/** The code to approve, large enough to read from the couch. Selecting it copies it. */
@Composable
private fun DeviceCodeCard(code: String?, copied: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val color = if (copied) VyooColors.AccentHover else VyooColors.Accent
    AdaptiveFocusCard(
        onClick = onClick,
        shape = shape,
        containerColor = VyooColors.Background,
        modifier = Modifier
            .fillMaxWidth()
            .border(width = 2.dp, color = color, shape = shape),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            BasicText(
                text = code ?: "---- ----",
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 36.sp, stepSize = 1.sp),
                style = MaterialTheme.typography.displaySmall.copy(
                    color = color,
                    letterSpacing = 3.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (copied) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = VyooColors.AccentHover,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = when {
                        copied -> "Copied to clipboard"
                        LocalIsTv.current -> "Select to copy code"
                        else -> "Tap code to copy"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (copied) VyooColors.AccentHover else VyooColors.TextMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
