package io.github.kuucheen.bettergithub.feature.auth

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal sealed interface SignInStep {
    /** Choosing how to sign in. */
    data object Start : SignInStep

    /** Entering the address of another GitHub server. */
    data object Server : SignInStep

    /** Pasting a personal access token. */
    data object Token : SignInStep

    /** Entering [code] in the browser. [failure] says why it can't be used any more. */
    data class Device(val code: DeviceCode, val failure: String? = null) : SignInStep

    /** The token works, but not for everything. */
    data class Review(val owner: TokenOwner) : SignInStep
}

/** [clientId] is the OAuth app on [host]; without one, only tokens can be used there. */
internal data class SignInState(
    val clientId: String,
    val host: GitHubHost = GitHubHost.GitHubCom,
    val step: SignInStep = SignInStep.Start,
    val busy: Boolean = false,
    val error: String? = null,
    val finished: Boolean = false,
)

internal class SignInModel(
    private val oauth: OAuthConfig,
    private val servers: ServerLookup,
    private val deviceFlow: DeviceFlow,
    private val tokens: TokenCheck,
    private val accounts: AccountManager,
) : ScreenModel() {
    // Whoever signs in again because a token expired is on the same server as before.
    private val _state = MutableStateFlow(accounts.current().host.let { SignInState(clientIdOn(it), it) })
    val state: StateFlow<SignInState> = _state.asStateFlow()

    private var job: Job? = null

    /** A checked token that waits for the user to accept its limits. */
    private var pendingToken: String? = null

    private fun clientIdOn(host: GitHubHost) = if (host == GitHubHost.GitHubCom) oauth.clientId else ""

    fun open(step: SignInStep) {
        job?.cancel()
        pendingToken = null
        _state.update { it.copy(step = step, busy = false, error = null) }
    }

    fun back() = open(SignInStep.Start)

    fun useGitHubCom() {
        job?.cancel()
        _state.update { it.copy(host = GitHubHost.GitHubCom, clientId = oauth.clientId, busy = false, error = null) }
    }

    fun useServer(address: String, clientId: String) = attempt {
        val host = servers.find(address)
        val app = if (host == GitHubHost.GitHubCom) oauth.clientId else clientId.trim()
        _state.update { it.copy(host = host, clientId = app, step = SignInStep.Start) }
    }

    /** Shows a code to enter in the browser, then waits until that is done. */
    fun signInWithBrowser() = attempt {
        val (clientId, host) = _state.value
        val code = deviceFlow.requestCode(host, clientId)
        _state.update { it.copy(step = SignInStep.Device(code), busy = false) }
        when (val result = deviceFlow.awaitToken(host, clientId, code)) {
            is DeviceFlowResult.Refused -> _state.update { it.copy(step = SignInStep.Device(code, result.reason)) }
            is DeviceFlowResult.Granted -> {
                _state.update { it.copy(busy = true) }
                try {
                    review(host, result.token)
                } catch (e: GitHubException) {
                    _state.update { it.copy(step = SignInStep.Device(code, e.message)) }
                }
            }
        }
    }

    fun signInWithToken(token: String) = attempt {
        val trimmed = token.trim()
        tokenProblem(trimmed)?.let { throw GitHubException.Validation(it) }
        review(_state.value.host, trimmed)
    }

    /** Signs in although the token can't do everything. */
    fun acceptLimits() = attempt { pendingToken?.let { signIn(_state.value.host, it) } }

    /** [host] is the one the token came from or was meant for. It must not be sent to any other. */
    private suspend fun review(host: GitHubHost, token: String) {
        val owner = tokens.check(host, token)
        if (owner.scopes != null && host.missingScopes(owner.scopes).isEmpty()) {
            signIn(host, token)
        } else {
            pendingToken = token
            _state.update { it.copy(step = SignInStep.Review(owner)) }
        }
    }

    private suspend fun signIn(host: GitHubHost, token: String) {
        accounts.signIn(host, token)
        pendingToken = null
        _state.update { it.copy(finished = true) }
    }

    private fun attempt(block: suspend () -> Unit) {
        job?.cancel()
        job = viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try {
                block()
            } catch (e: GitHubException) {
                _state.update { it.copy(error = e.message) }
            }
            _state.update { it.copy(busy = false) }
        }
    }
}
