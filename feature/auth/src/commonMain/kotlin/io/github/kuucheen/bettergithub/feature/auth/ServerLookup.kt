package io.github.kuucheen.bettergithub.feature.auth

import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import kotlin.coroutines.cancellation.CancellationException

/** Checks whether an address the user typed belongs to a GitHub server. */
internal class ServerLookup(private val http: HttpClient) {
    /** Throws a [GitHubException] that says what is wrong with [address]. */
    suspend fun find(address: String): GitHubHost {
        val name = hostName(address) ?: throw GitHubException.Validation("Enter a host name such as github.example.com.")
        val host = GitHubHost.enterprise(name)
        val response = try {
            http.get("${host.apiUrl}/meta")
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            throw GitHubException.Validation("Can't reach $name. Check the address and your connection. Some servers are only reachable through a VPN.")
        }
        // Servers in private mode answer with 401, but still reveal that they are GitHub.
        val answers = response.status in setOf(HttpStatusCode.OK, HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden)
        val isGitHub = response.headers.names().any { it.startsWith("X-GitHub-", ignoreCase = true) }
        if (!answers || !isGitHub) throw GitHubException.Validation("There is no GitHub server at $name.")
        return host
    }
}

private val HOST_NAME = Regex("""[a-z0-9-]+(\.[a-z0-9-]+)*(:\d{1,5})?""")

/** Finds the host name in what people paste: a bare name, or the address of any page. */
internal fun hostName(address: String): String? =
    address.trim().lowercase().substringAfter("://").substringBefore('/').removePrefix("www.").takeIf { HOST_NAME.matches(it) }
