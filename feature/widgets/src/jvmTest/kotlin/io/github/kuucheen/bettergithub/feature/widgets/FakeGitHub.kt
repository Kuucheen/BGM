package io.github.kuucheen.bettergithub.feature.widgets

import com.russhwolf.settings.PropertiesSettings
import io.github.kuucheen.bettergithub.core.data.Account
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.data.AccountsState
import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.data.SecureStore
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.ktor.client.HttpClient
import java.util.Properties
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath

internal val mona = Account(GitHubHost.GitHubCom, 1, "mona", null, "")
internal val hubot = Account(GitHubHost.GitHubCom, 2, "hubot", null, "")

/** Deleted after the tests, because some of them write down what the user of the proxy works on. */
internal fun temporaryFolder(): Path = createTempDirectory("widgets-test").toFile()
    .also { Runtime.getRuntime().addShutdownHook(Thread { it.deleteRecursively() }) }
    .toOkioPath()

/** Everything widgets need, with [http] in place of GitHub. The first of the [signedIn] accounts is the active one. */
internal class FakeApp(http: HttpClient, signedIn: List<Account> = listOf(mona, hubot)) {
    private val settings = PropertiesSettings(Properties()).apply {
        putString("accounts", Json.encodeToString(AccountsState(signedIn, signedIn.first().id)))
    }
    private val secrets = object : SecureStore {
        override fun get(key: String) = key
        override fun put(key: String, value: String) = Unit
        override fun remove(key: String) = Unit
    }
    val accounts = AccountManager(settings, secrets, http, ResponseCache(FileSystem.SYSTEM, temporaryFolder(), Dispatchers.Default))
    val recents = RecentStore(settings, accounts)
    val folder = temporaryFolder()
    val store = WidgetStore(FileSystem.SYSTEM, folder)
    val updater = WidgetUpdater(accounts, recents, store)
}
