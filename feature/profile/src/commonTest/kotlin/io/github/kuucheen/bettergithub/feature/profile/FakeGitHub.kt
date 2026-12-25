package io.github.kuucheen.bettergithub.feature.profile

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import okio.FileSystem

private const val ANSWER_MILLIS = 100L

/** Answers GET requests from [answers], by path, and remembers everything that would have changed something. */
class FakeGitHub(dispatcher: CoroutineDispatcher, private val answers: Map<String, String> = emptyMap()) {
    val changes = mutableListOf<String>()

    /** The status of all answers to changes. */
    var changeStatus = HttpStatusCode.OK

    private val engine = MockEngine(
        MockEngineConfig().apply {
            this.dispatcher = dispatcher
            addHandler { request ->
                val path = request.url.encodedPath
                if (request.method == HttpMethod.Get) {
                    val answer = answers[path]
                    respond(answer ?: """{"message":"Not Found"}""", if (answer == null) HttpStatusCode.NotFound else HttpStatusCode.OK)
                } else {
                    delay(ANSWER_MILLIS)
                    changes += listOfNotNull(request.method.value, path, (request.body as? TextContent)?.text).joinToString(" ")
                    respond("""{"message":"No"}""", changeStatus)
                }
            }
        },
    )

    val client = GitHubClient(
        HttpClient(engine),
        ResponseCache(FileSystem.SYSTEM, FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "profile-test-${Random.nextLong()}", dispatcher),
    ) { Session(GitHubHost.GitHubCom, "token", "test") }
}
