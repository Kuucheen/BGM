package io.github.kuucheen.bettergithub.feature.insights.security

import io.github.kuucheen.bettergithub.feature.insights.alerts.AlertKind
import io.github.kuucheen.bettergithub.feature.insights.alerts.Unavailable
import io.github.kuucheen.bettergithub.feature.insights.alerts.unavailable
import io.github.kuucheen.bettergithub.feature.insights.graphql.SecurityOverviewQuery
import io.github.kuucheen.bettergithub.feature.insights.graphql.fragment.PolicyFiles
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** The file with the security policy. Organizations can share one through their repository called `.github`. */
internal data class PolicyFile(val repo: RepoId, val path: String)

internal data class SecurityOverview(val policy: PolicyFile?, val branch: String?)

/** How many alerts are open, or why that is not known. [hasMore] means there are more than [count]. */
internal data class AlertStatus(val kind: AlertKind, val count: Int = 0, val hasMore: Boolean = false, val unavailable: Unavailable? = null)

@Serializable
private data class PrivateReporting(val enabled: Boolean)

internal class SecurityModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val overview: Loader<SecurityOverview> = loader {
        github.cachedQuery(SecurityOverviewQuery(repo.owner, repo.name)).map { cached ->
            val repository = cached.value.repository ?: throw GitHubException.NotFound()
            val own = repository.policyFiles.path()?.let { PolicyFile(repo, it) }
            val shared = cached.value.shared?.policyFiles?.path()?.let { PolicyFile(RepoId(repo.owner, ".github"), it) }
            Cached(
                SecurityOverview(own ?: shared.takeIf { repository.isSecurityPolicyEnabled == true }, repository.defaultBranchRef?.name),
                cached.isFresh,
            )
        }
    }

    /** Whether anybody may report a vulnerability in private. */
    val acceptsReports: Loader<Boolean> = freshLoader {
        try {
            github.get<PrivateReporting>("/repos/$repo/private-vulnerability-reporting").enabled
        } catch (e: GitHubException) {
            // Private repositories don't have this setting, and answer with an error.
            if (e is GitHubException.Network) throw e else false
        }
    }

    val alerts: Loader<List<AlertStatus>> = freshLoader {
        coroutineScope { AlertKind.entries.map { async { status(it) } }.awaitAll() }
    }

    private suspend fun status(kind: AlertKind): AlertStatus = try {
        val page = github.getPage<JsonElement>(
            "/repos/$repo/${kind.path}/alerts",
            null,
            "state" to "open",
            "hide_secret" to true.takeIf { kind == AlertKind.SecretScanning },
            perPage = 100,
        )
        AlertStatus(kind, page.items.size, hasMore = page.nextCursor != null)
    } catch (e: GitHubException) {
        AlertStatus(kind, unavailable = e.unavailable() ?: throw e)
    }

    private fun PolicyFiles.path(): String? = when {
        inGitHub != null -> ".github/SECURITY.md"
        inRoot != null -> "SECURITY.md"
        inDocs != null -> "docs/SECURITY.md"
        else -> null
    }
}

internal class PolicyModel(file: PolicyFile, private val github: GitHubClient) : ScreenModel() {
    val html: Loader<String> = freshLoader {
        github.getText("/repos/${file.repo}/contents/${file.path.encodePath()}", accept = "application/vnd.github.html")
    }
}
