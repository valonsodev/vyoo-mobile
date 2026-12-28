package dev.valonso.vyoo.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.valonso.vyoo.data.api.DevicePollResult
import dev.valonso.vyoo.data.api.KyooUrl
import dev.valonso.vyoo.data.model.DeviceLoginResponse
import dev.valonso.vyoo.data.model.ServerAuthInfo
import dev.valonso.vyoo.data.repo.ServerCandidate
import dev.valonso.vyoo.data.repo.ServerRepository
import dev.valonso.vyoo.data.repo.deviceName
import dev.valonso.vyoo.util.runSuspendCatching
import dev.valonso.vyoo.util.userMessage
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SetupStage {
    SERVER_ADDRESS,
    AUTHENTICATE,
    DEVICE_CODE,
}

data class SetupUiState(
    val stage: SetupStage = SetupStage.SERVER_ADDRESS,
    val serverUrlInput: String = "",
    val serverNameInput: String = "",
    val customHeadersInput: String = "",
    val showAdvancedHeaders: Boolean = false,
    val normalizedUrl: String = "",
    val serverInfo: ServerAuthInfo? = null,
    val loginInput: String = "",
    val emailInput: String = "",
    val passwordInput: String = "",
    val registerMode: Boolean = false,
    val deviceLogin: DeviceLoginResponse? = null,
    val deviceSecondsLeft: Long = 0L,
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
    val completed: Boolean = false,
)

/** Adding a server: its address, then a way to sign in to it. */
@Inject
class SetupViewModel(private val servers: ServerRepository) : ViewModel() {
    private val _state = MutableStateFlow(SetupUiState())
    val state: StateFlow<SetupUiState> = _state.asStateFlow()

    private var submitJob: Job? = null
    private var pollJob: Job? = null

    /** Applies what the user typed or toggled, and clears the error it may have been answering. */
    fun edit(transform: (SetupUiState) -> SetupUiState) = _state.update { transform(it).copy(errorMessage = null) }

    fun backToServerAddress() = goBackTo(SetupStage.SERVER_ADDRESS)

    fun backToAuthenticate() = goBackTo(SetupStage.AUTHENTICATE)

    private fun goBackTo(stage: SetupStage) {
        // Signing in must not go through after the user turned back from it.
        submitJob?.cancel()
        pollJob?.cancel()
        _state.update { it.copy(stage = stage, deviceLogin = null, isBusy = false, errorMessage = null) }
    }

    /** Checks there is a Kyoo server at the address typed, and moves on to signing in. */
    fun probeServer() = submit("Could not reach Kyoo server at ${_state.value.serverUrlInput}.") { input ->
        val url = KyooUrl.normalizeServerUrl(input.serverUrlInput)
        val info = servers.probe(input.copy(normalizedUrl = url).candidate())
        _state.update { it.copy(normalizedUrl = url, serverInfo = info, stage = SetupStage.AUTHENTICATE) }
    }

    fun submitCredentials(isTv: Boolean) {
        val input = _state.value
        val problem = when {
            input.loginInput.isBlank() || input.passwordInput.isBlank() -> "Enter both username and password."
            input.registerMode && input.emailInput.isBlank() -> "Enter an email address to create an account."
            else -> null
        }
        if (problem != null) {
            _state.update { it.copy(errorMessage = problem) }
            return
        }
        submit("Sign in failed.") {
            val login = input.loginInput.trim()
            if (input.registerMode) {
                servers.register(input.candidate(), input.emailInput.trim(), login, input.passwordInput, deviceName(isTv))
            } else {
                servers.signIn(input.candidate(), login, input.passwordInput, deviceName(isTv))
            }
            _state.update { it.copy(completed = true) }
        }
    }

    fun signInAsGuest() = submit("Guest sign-in failed.") { input ->
        servers.signInAsGuest(input.candidate())
        _state.update { it.copy(completed = true) }
    }

    /** Gets a code to approve on another device, and waits for that. */
    fun startDeviceCodeLogin(isTv: Boolean) {
        pollJob?.cancel()
        submit("Could not start device-code sign-in.") { input ->
            val device = servers.startDeviceLogin(input.candidate(), deviceName(isTv))
            _state.update {
                it.copy(stage = SetupStage.DEVICE_CODE, deviceLogin = device, deviceSecondsLeft = device.expiresIn)
            }
            pollJob = viewModelScope.launch { awaitApproval(input.candidate(), device, deviceName(isTv)) }
        }
    }

    private suspend fun awaitApproval(server: ServerCandidate, device: DeviceLoginResponse, deviceName: String) {
        val pollEverySeconds = device.interval.coerceAtLeast(2L)
        for (elapsed in 1..device.expiresIn) {
            delay(1_000L)
            _state.update { it.copy(deviceSecondsLeft = device.expiresIn - elapsed) }
            if (elapsed % pollEverySeconds != 0L) continue
            // A failed poll is retried on the next turn.
            val result = runSuspendCatching { servers.pollDeviceLogin(server, device.deviceCode, deviceName) }.getOrNull()
            when (result) {
                is DevicePollResult.Approved -> {
                    _state.update { it.copy(completed = true) }
                    return
                }
                DevicePollResult.Expired -> break
                DevicePollResult.Pending, null -> Unit
            }
        }
        _state.update { it.copy(errorMessage = "Code expired — request a new code.", deviceSecondsLeft = 0L) }
    }

    private fun SetupUiState.candidate() =
        ServerCandidate(baseUrl = normalizedUrl, customHeaders = customHeadersInput, name = serverNameInput)

    /** Runs one step at a time with what is typed now, showing its error if it fails. */
    private fun submit(fallbackError: String, block: suspend (SetupUiState) -> Unit) {
        val input = _state.value
        if (input.isBusy) return
        _state.update { it.copy(isBusy = true, errorMessage = null) }
        submitJob = viewModelScope.launch {
            runSuspendCatching { block(input) }
                .onFailure { e -> _state.update { it.copy(errorMessage = e.userMessage(fallbackError)) } }
            _state.update { it.copy(isBusy = false) }
        }
    }
}
