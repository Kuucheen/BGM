package io.github.kuucheen.bettergithub.feature.auth

import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okio.IOException

private const val PENDING = """{"error":"authorization_pending"}"""
private const val GRANTED = """{"access_token":"gho_secret","token_type":"bearer","scope":"repo"}"""

@OptIn(ExperimentalCoroutinesApi::class)
class DeviceFlowTest {
    private val requests = mutableListOf<Pair<String, Parameters>>()
    private val code = DeviceCode("device", "WDJB-MJHT", "https://github.com/login/device", expiresIn = 900, interval = 5)

    /** Answers one request after the other. An empty answer stands for a broken connection. */
    private fun TestScope.flow(vararg answers: String): DeviceFlow {
        val config = MockEngineConfig().apply {
            dispatcher = StandardTestDispatcher(testScheduler)
            addHandler { request ->
                assertEquals("application/json", request.headers[HttpHeaders.Accept])
                requests += request.url.toString() to assertIs<FormDataContent>(request.body).formData
                val answer = answers[requests.lastIndex.coerceAtMost(answers.lastIndex)]
                if (answer.isEmpty()) throw IOException("No connection") else respond(answer)
            }
        }
        return DeviceFlow(HttpClient(MockEngine(config)))
    }

    private suspend fun DeviceFlow.await() = awaitToken(GitHubHost.GitHubCom, "client", code)

    @Test
    fun requestsCodeWithAllScopes() = runTest {
        val answer = """{"device_code":"d","user_code":"WDJB-MJHT","verification_uri":"https://github.com/login/device","expires_in":600,"interval":7}"""
        val received = flow(answer).requestCode(GitHubHost.GitHubCom, "client")
        assertEquals("WDJB-MJHT", received.userCode)
        assertEquals(7, received.interval)
        val (url, form) = requests.single()
        assertEquals("https://github.com/login/device/code", url)
        assertEquals("client", form["client_id"])
        assertEquals(GitHubHost.GitHubCom.scopes().map { it.name }, assertNotNull(form["scope"]).split(' '))
    }

    @Test
    fun explainsDisabledDeviceFlow() = runTest {
        val error = assertFailsWith<GitHubException.Validation> {
            flow("""{"error":"device_flow_disabled"}""").requestCode(GitHubHost.GitHubCom, "client")
        }
        assertEquals("This OAuth app doesn't allow signing in with a code. Use a token instead.", error.message)
    }

    @Test
    fun waitsTheIntervalBetweenAttempts() = runTest {
        val result = flow(PENDING, PENDING, GRANTED).await()
        assertEquals("gho_secret", assertIs<DeviceFlowResult.Granted>(result).token)
        assertEquals(15_000, currentTime)
        assertEquals("urn:ietf:params:oauth:grant-type:device_code", requests.last().second["grant_type"])
        assertEquals("device", requests.last().second["device_code"])
    }

    @Test
    fun slowsDownWhenAsked() = runTest {
        flow("""{"error":"slow_down","interval":10}""", """{"error":"slow_down"}""", GRANTED).await()
        // 5 seconds at first, then the 10 GitHub asked for, then 5 more.
        assertEquals(30_000, currentTime)
    }

    @Test
    fun survivesConnectionProblems() = runTest {
        assertIs<DeviceFlowResult.Granted>(flow("", "<html>Bad gateway</html>", GRANTED).await())
    }

    @Test
    fun stopsWhenTheUserRefuses() = runTest {
        val result = assertIs<DeviceFlowResult.Refused>(flow(PENDING, """{"error":"access_denied"}""").await())
        assertEquals("You cancelled the request in the browser.", result.reason)
        assertEquals(2, requests.size)
    }

    @Test
    fun stopsWhenTheCodeExpires() = runTest {
        assertEquals("The code has expired.", assertIs<DeviceFlowResult.Refused>(flow("""{"error":"expired_token"}""").await()).reason)
    }

    @Test
    fun givesUpAfterTheLifetimeOfTheCode() = runTest {
        assertEquals("The code has expired.", assertIs<DeviceFlowResult.Refused>(flow(PENDING).await()).reason)
        assertEquals(900_000, currentTime)
    }
}
