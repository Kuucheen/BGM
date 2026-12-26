package io.github.kuucheen.bettergithub.feature.widgets

import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.createHttpClient
import java.net.Socket
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Assume

/** Loads all widgets with real data, see AGENTS.md for the proxy this needs. */
class WidgetLoaderLiveTest {
    @Test
    fun everyKindLoads() {
        Assume.assumeTrue("Start tools/api-proxy.mjs first", runCatching { Socket("localhost", 8787).close() }.isSuccess)
        val address = "http://localhost:8787"
        val proxy = GitHubHost("https://github.com", address, "$address/graphql", address)
        val app = FakeApp(createHttpClient(), listOf(mona.copy(host = proxy)))
        app.recents.set(RecentStore.FAVORITES, listOf("cli/cli", "Primer/react"))
        val keys = WidgetKind.entries.map { WidgetKey(it, "cli/cli".takeIf { _ -> it.needsRepository }) }.toSet()
        assertTrue(runBlocking { app.updater.update(keys) })
        for (key in keys) {
            val content = assertNotNull(app.store.content(key), "$key")
            println("$key: $content")
            assertNull(content.problem, "$key")
        }
        assertTrue(runBlocking { app.updater.repositories() }.size > 2)
    }
}
