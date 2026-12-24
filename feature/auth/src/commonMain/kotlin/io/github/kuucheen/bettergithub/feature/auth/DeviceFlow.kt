package io.github.kuucheen.bettergithub.feature.auth

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.ktor.client.HttpClient
import io.ktor.client.request.accept
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.parameters
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable

/** What the user types on [verificationUri] to let the app in. [deviceCode] is secret and only sent to GitHub. */
@Serializable
internal class DeviceCode(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiresIn: Int = 900,
    val interval: Int = 5,
)

internal sealed interface DeviceFlowResult {
    class Granted(val token: String) : DeviceFlowResult
    class Refused(val reason: String) : DeviceFlowResult
}

/**
 * Signs in through the browser without a password or client secret, see
 * https://docs.github.com/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps#device-flow
 */
internal class DeviceFlow(private val http: HttpClient) {
    @Serializable
    private class CodeAnswer(
        val deviceCode: String? = null,
        val userCode: String? = null,
        val verificationUri: String? = null,
        val expiresIn: Int = 900,
        val interval: Int = 5,
        val error: String? = null,
        val errorDescription: String? = null,
    )

    @Serializable
    private class TokenAnswer(
        val accessToken: String? = null,
        val interval: Int? = null,
        val error: String? = null,
        val errorDescription: String? = null,
    )

    suspend fun requestCode(host: GitHubHost, clientId: String): DeviceCode {
        val scopes = host.scopes().joinToString(" ") { it.name }
        val answer = post(CodeAnswer.serializer(), "${host.webUrl}/login/device/code", "client_id" to clientId, "scope" to scopes)
        if (answer.deviceCode == null || answer.userCode == null || answer.verificationUri == null) {
            throw GitHubException.Validation(
                when (answer.error) {
                    "device_flow_disabled" -> "This OAuth app doesn't allow signing in with a code. Use a token instead."
                    "incorrect_client_credentials", "Not Found" -> "${host.name} doesn't know this OAuth app. Check its client ID, or use a token."
                    else -> answer.errorDescription ?: "GitHub didn't send a code. Try again, or use a token."
                },
            )
        }
        return DeviceCode(answer.deviceCode, answer.userCode, answer.verificationUri, answer.expiresIn, answer.interval)
    }

    /** Waits until the user has entered the code in the browser, refused it, or let it expire. */
    suspend fun awaitToken(host: GitHubHost, clientId: String, code: DeviceCode): DeviceFlowResult =
        withTimeoutOrNull(code.expiresIn.seconds) { poll(host, clientId, code) } ?: expired

    private suspend fun poll(host: GitHubHost, clientId: String, code: DeviceCode): DeviceFlowResult {
        var interval = code.interval.seconds
        while (true) {
            delay(interval)
            val answer = try {
                post(
                    TokenAnswer.serializer(),
                    "${host.webUrl}/login/oauth/access_token",
                    "client_id" to clientId,
                    "device_code" to code.deviceCode,
                    "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                )
            } catch (_: GitHubException) {
                // Android cuts connections while the browser is in front. The next attempt will tell.
                continue
            }
            if (answer.accessToken != null) return DeviceFlowResult.Granted(answer.accessToken)
            when (answer.error) {
                "authorization_pending" -> Unit
                "slow_down" -> interval = answer.interval?.seconds ?: (interval + 5.seconds)
                "expired_token" -> return expired
                "access_denied" -> return DeviceFlowResult.Refused("You cancelled the request in the browser.")
                else -> return DeviceFlowResult.Refused(answer.errorDescription ?: "GitHub refused the code.")
            }
        }
    }

    private suspend fun <T> post(serializer: DeserializationStrategy<T>, url: String, vararg fields: Pair<String, String>): T {
        val text = try {
            http.submitForm(url, parameters { fields.forEach { (name, value) -> append(name, value) } }) {
                accept(ContentType.Application.Json)
            }.bodyAsText()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw GitHubException.Network(e)
        }
        return try {
            GitHubClient.json.decodeFromString(serializer, text)
        } catch (_: IllegalArgumentException) {
            // Without the cause, whose message quotes the response.
            throw GitHubException.Unexpected("GitHub sent a response the app doesn't understand.")
        }
    }

    private companion object {
        val expired = DeviceFlowResult.Refused("The code has expired.")
    }
}
