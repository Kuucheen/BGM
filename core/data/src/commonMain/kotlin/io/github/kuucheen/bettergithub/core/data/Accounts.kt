package io.github.kuucheen.bettergithub.core.data

import com.russhwolf.settings.Settings
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import io.ktor.client.HttpClient
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A signed-in account. The token is kept separately in the [SecureStore]. */
@Serializable
data class Account(
    val host: GitHubHost,
    val userId: Long,
    val login: String,
    val name: String?,
    val avatarUrl: String,
) {
    val id: String get() = "$userId@${host.name}"
}

@Serializable
data class AccountsState(val accounts: List<Account> = emptyList(), val activeId: String? = null) {
    val active: Account? get() = accounts.firstOrNull { it.id == activeId }
}

@Serializable
private data class UserResponse(val id: Long, val login: String, val name: String? = null, val avatarUrl: String)

/** Keeps track of signed-in accounts and provides the credentials of the active one to all requests. */
class AccountManager(
    private val settings: Settings,
    private val secrets: SecureStore,
    private val http: HttpClient,
    private val cache: ResponseCache,
) : SessionProvider {
    private val _state: MutableStateFlow<AccountsState>
    val state: StateFlow<AccountsState> get() = _state.asStateFlow()

    private val tokens: MutableStateFlow<Map<String, String>>

    init {
        val stored = load()
        val found = stored.accounts.mapNotNull { account -> secrets.get(tokenKey(account.id))?.let { account.id to it } }.toMap()
        tokens = MutableStateFlow(found)
        // A backup restores accounts on a new device, but not their tokens. Without those nothing works.
        val usable = stored.accounts.filter { it.id in found }
        _state = MutableStateFlow(AccountsState(usable, stored.activeId?.takeIf { it in found } ?: usable.firstOrNull()?.id))
    }

    override fun current(): Session = sessionOf(_state.value.active)

    /** The credentials of any account, for background work that covers all of them. */
    fun sessionOf(account: Account?): Session = Session(
        host = account?.host ?: GitHubHost.GitHubCom,
        token = account?.let { tokens.value[it.id] },
        cacheId = account?.id ?: "signed-out",
    )

    /** A client that always acts as [account], independent of which one is active. */
    fun clientFor(account: Account): GitHubClient = GitHubClient(http, cache) { sessionOf(account) }

    /** Checks [token] with GitHub and stores it. Its account becomes the active one if [activate] is set or no other is active. */
    suspend fun signIn(host: GitHubHost, token: String, activate: Boolean = true): Account {
        val session = Session(host, token.trim(), "sign-in")
        val user = GitHubClient(http, cache) { session }.get<UserResponse>("/user")
        cache.clear(session.cacheId)
        val account = Account(host, user.id, user.login, user.name, user.avatarUrl)
        secrets.put(tokenKey(account.id), token.trim())
        tokens.update { it + (account.id to token.trim()) }
        update { state ->
            val isKnown = state.accounts.any { it.id == account.id }
            AccountsState(
                accounts = if (isKnown) state.accounts.map { if (it.id == account.id) account else it } else state.accounts + account,
                activeId = if (activate || state.activeId == null) account.id else state.activeId,
            )
        }
        return account
    }

    fun switchTo(accountId: String) = update { state ->
        if (state.accounts.any { it.id == accountId }) state.copy(activeId = accountId) else state
    }

    /** Forgets the account, its token and everything stored for it, such as drafts, recent items and responses. */
    suspend fun signOut(accountId: String) {
        secrets.remove(tokenKey(accountId))
        tokens.update { it - accountId }
        update { state ->
            val rest = state.accounts.filter { it.id != accountId }
            AccountsState(rest, if (state.activeId == accountId) rest.firstOrNull()?.id else state.activeId)
        }
        settings.keys.filter { ":$accountId:" in "$it:" }.forEach(settings::remove)
        // Whoever asked for this may be gone by now, since the screens of the account close.
        withContext(NonCancellable) { cache.clear(accountId) }
    }

    private fun update(change: (AccountsState) -> AccountsState) {
        _state.update(change)
        settings.putString(KEY, Json.encodeToString(_state.value))
    }

    private fun load(): AccountsState = settings.getStringOrNull(KEY)
        ?.let { runCatching { Json.decodeFromString<AccountsState>(it) }.getOrNull() }
        ?: AccountsState()

    private fun tokenKey(accountId: String) = "token:$accountId"

    private companion object {
        const val KEY = "accounts"
    }
}
