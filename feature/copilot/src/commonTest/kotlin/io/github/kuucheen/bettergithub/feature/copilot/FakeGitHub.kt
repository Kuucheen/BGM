package io.github.kuucheen.bettergithub.feature.copilot

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import okio.FileSystem

/**
 * Answers from [answers] and remembers in [changes] what would have changed something. Keys are `METHOD /path`, where GET can
 * be left out, or the names of GraphQL operations. An answer that is a number stands for an empty response with that status.
 */
internal class FakeGitHub(dispatcher: CoroutineDispatcher, private val answers: Map<String, String>, scopes: String = "repo, codespace") {
    val changes = mutableListOf<String>()

    private val engine = MockEngine(
        MockEngineConfig().apply {
            this.dispatcher = dispatcher
            addHandler { request ->
                val text = (request.body as? TextContent)?.text
                val operation = text?.let { Regex(""""operationName":"(\w+)"""").find(it)?.groupValues?.get(1) }
                val path = request.url.encodedPath
                val key = operation ?: if (request.method == HttpMethod.Get) path else "${request.method.value} $path"
                if (operation == null && request.method != HttpMethod.Get) {
                    // Slow enough for a test to see what the screen shows in the meantime.
                    delay(100)
                    changes += listOfNotNull(key, text).joinToString(" ")
                }
                val answer = answers[key] ?: "404"
                val status = answer.toIntOrNull()
                respond(
                    if (status == null) answer else "{}",
                    HttpStatusCode.fromValue(status ?: 200),
                    headersOf(HttpHeaders.ContentType to listOf("application/json"), "X-OAuth-Scopes" to listOf(scopes)),
                )
            }
        },
    )

    val client = GitHubClient(
        HttpClient(engine),
        ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "copilot-test-${Random.nextLong()}", dispatcher),
    ) { Session(GitHubHost.GitHubCom, "token", "test") }
}
