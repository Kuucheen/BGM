package io.github.kuucheen.bettergithub.feature.notifications

import com.russhwolf.settings.PropertiesSettings
import io.github.kuucheen.bettergithub.core.data.Account
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.data.AccountsState
import io.github.kuucheen.bettergithub.core.data.SecureStore
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.encodedPath
import java.util.Properties
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.serialization.json.Json
import okio.FileSystem

internal val mona = Account(GitHubHost.GitHubCom, 1, "mona", null, "")
internal val hubot = Account(GitHubHost.GitHubCom, 2, "hubot", null, "")

/** Answers like GitHub with [inbox] as the unread notifications, and records everything that would change something. */
internal class FakeGitHub(dispatcher: CoroutineDispatcher, signedIn: List<Account> = listOf(mona)) {
    var inbox: List<NotificationThread> = emptyList()
    var status = HttpStatusCode.OK
    val changes = mutableListOf<String>()

    /** What the requests in [changes] were authorized with. */
    val tokens = mutableListOf<String?>()
    val settings = PropertiesSettings(Properties()).apply { putString("accounts", Json.encodeToString(AccountsState(signedIn, mona.id))) }

    private val http = HttpClient(
        MockEngine(
            MockEngineConfig().apply {
                this.dispatcher = dispatcher
                addHandler { request ->
                    val path = request.url.encodedPath
                    when {
                        path == "/graphql" -> respond("""{"data":{}}""")
                        request.method == HttpMethod.Get -> respond(GitHubClient.json.encodeToString(inbox))
                        else -> {
                            changes += listOfNotNull(request.method.value, path, (request.body as? TextContent)?.text).joinToString(" ")
                            tokens += request.headers["Authorization"]?.removePrefix("Bearer ")
                            respond("", status)
                        }
                    }
                }
            },
        ),
    )
    private val secrets = object : SecureStore {
        override fun get(key: String) = key
        override fun put(key: String, value: String) = Unit
        override fun remove(key: String) = Unit
    }
    private val cache = ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "notifications-test-${Random.nextLong()}", dispatcher)
    val accounts = AccountManager(settings, secrets, http, cache)
    val client = accounts.clientFor(mona)
}
