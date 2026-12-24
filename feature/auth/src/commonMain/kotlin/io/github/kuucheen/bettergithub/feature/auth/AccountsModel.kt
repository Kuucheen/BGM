package io.github.kuucheen.bettergithub.feature.auth

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.Account
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.data.AccountsState
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the token of an account can be used for. */
internal sealed interface TokenAccess {
    /** Fine-grained tokens have no [scopes]. */
    data class Working(val scopes: Set<String>?) : TokenAccess

    /** The token expired, was revoked, or got lost. */
    data object Rejected : TokenAccess
}

/** The form for replacing the token of [account]. */
internal data class TokenReplacement(val account: Account, val busy: Boolean = false, val error: String? = null)

internal class AccountsModel(private val accounts: AccountManager, private val tokens: TokenCheck) : ScreenModel() {
    val state: StateFlow<AccountsState> = accounts.state

    private val _access = MutableStateFlow<Map<String, TokenAccess>>(emptyMap())

    /** By account id. Accounts that couldn't be checked, for example without a connection, are missing. */
    val access: StateFlow<Map<String, TokenAccess>> = _access.asStateFlow()

    private val _replacement = MutableStateFlow<TokenReplacement?>(null)
    val replacement: StateFlow<TokenReplacement?> = _replacement.asStateFlow()

    init {
        accounts.state.value.accounts.forEach(::checkAccess)
    }

    fun switchTo(account: Account) = accounts.switchTo(account.id)

    fun signOut(account: Account) = action("sign-out") { accounts.signOut(account.id) }

    fun startReplacing(account: Account) {
        _replacement.value = TokenReplacement(account)
    }

    fun stopReplacing() {
        _replacement.value = null
    }

    fun replaceToken(token: String) {
        val account = _replacement.value?.account ?: return
        viewModelScope.launch {
            _replacement.value = TokenReplacement(account, busy = true)
            try {
                store(account, token.trim())
                _replacement.value = null
                showMessage("Token replaced")
            } catch (e: GitHubException) {
                _replacement.update { it?.copy(busy = false, error = e.message) }
            }
        }
    }

    private suspend fun store(account: Account, token: String) {
        tokenProblem(token)?.let { throw GitHubException.Validation(it) }
        val owner = tokens.check(account.host, token)
        if (owner.userId != account.userId) {
            throw GitHubException.Validation("This token belongs to ${owner.login}. To use it, add that account instead.")
        }
        val activeId = accounts.state.value.activeId
        accounts.signIn(account.host, token)
        // Signing in activates the account, but only its token should change.
        if (activeId != null) accounts.switchTo(activeId)
        _access.update { it + (account.id to TokenAccess.Working(owner.scopes)) }
    }

    private fun checkAccess(account: Account) {
        viewModelScope.launch {
            val token = accounts.sessionOf(account).token
            val access = try {
                if (token == null) TokenAccess.Rejected else TokenAccess.Working(tokens.check(account.host, token).scopes)
            } catch (_: GitHubException.Unauthorized) {
                TokenAccess.Rejected
            } catch (_: GitHubException) {
                return@launch
            }
            _access.update { it + (account.id to access) }
        }
    }
}
