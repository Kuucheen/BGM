package io.github.kuucheen.bettergithub.core.network

import kotlin.time.Instant

/** Everything that can go wrong when talking to GitHub, with a [message] that can be shown to the user. */
sealed class GitHubException(override val message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** The token is missing, expired or revoked. */
    class Unauthorized(message: String = "You need to sign in to do that.") : GitHubException(message)

    /** Signed in, but not allowed. [missingScopes] lists token scopes that would help, if GitHub named any. */
    class Forbidden(message: String, val missingScopes: Set<String> = emptySet()) : GitHubException(message)

    /** The organization enforces SAML single sign-on. The user has to authorize the token at [authorizeUrl]. */
    class SsoRequired(val authorizeUrl: String?) :
        GitHubException("This organization requires single sign-on. Authorize your token for it, then try again.")

    class NotFound(message: String = "Not found, or you don't have access to it.") : GitHubException(message)

    class RateLimited(val resetAt: Instant?) :
        GitHubException("You have hit GitHub's rate limit. Please wait a little and try again.")

    /** GitHub rejected the input. [message] already contains the details. */
    class Validation(message: String) : GitHubException(message)

    class Conflict(message: String) : GitHubException(message)

    /** GitHub itself failed. [status] is null when GraphQL reports that inside an otherwise successful answer. */
    class Server(val status: Int? = null) :
        GitHubException("GitHub is having problems right now" + (if (status == null) "" else " (HTTP $status)") + ". Try again in a moment.")

    class Network(cause: Throwable) : GitHubException("Can't reach GitHub. Check your connection.", cause)

    class Unexpected(message: String, cause: Throwable? = null) : GitHubException(message, cause)
}
