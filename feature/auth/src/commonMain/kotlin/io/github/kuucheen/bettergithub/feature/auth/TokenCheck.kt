package io.github.kuucheen.bettergithub.feature.auth

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.ResponseCache
import io.github.kuucheen.bettergithub.core.network.Session
import io.ktor.client.HttpClient
import kotlinx.serialization.Serializable

/** Whom a token belongs to and what it may do. [scopes] is null for fine-grained tokens, which don't tell. */
internal data class TokenOwner(val userId: Long, val login: String, val avatarUrl: String, val scopes: Set<String>?)

/** Tries a token before it is stored, so the user learns about problems while the token is still at hand. */
internal class TokenCheck(private val http: HttpClient, private val cache: ResponseCache) {
    @Serializable
    private class UserResponse(val id: Long, val login: String, val avatarUrl: String)

    suspend fun check(host: GitHubHost, token: String): TokenOwner {
        val client = GitHubClient(http, cache) { Session(host, token, CACHE_ID) }
        try {
            val user = client.get<UserResponse>("/user")
            return TokenOwner(user.id, user.login, user.avatarUrl, client.scopes.value)
        } catch (_: GitHubException.Unauthorized) {
            throw GitHubException.Unauthorized(
                "${host.name} doesn't accept this token. It may be incomplete, expired or revoked. Copy it again or create a new one.",
            )
        } finally {
            cache.clear(CACHE_ID)
        }
    }

    private companion object {
        const val CACHE_ID = "token-check"
    }
}

/** Recognizes things that can't be a token without asking GitHub. Returns what to tell the user. */
internal fun tokenProblem(token: String): String? = when {
    token.startsWith("ssh-") || token.startsWith("-----BEGIN") -> "This is a key, not a token. Create a personal access token instead."
    token.any { it.isWhitespace() } -> "A token has no spaces or line breaks. Copy it again and paste nothing else."
    token.any { it !in '!'..'~' } -> "A token has only letters, digits and underscores. Copy it again and paste nothing else."
    token.length < MIN_TOKEN_LENGTH -> "This is too short for a token. Tokens usually start with ghp_ or github_pat_."
    else -> null
}

private const val MIN_TOKEN_LENGTH = 40
