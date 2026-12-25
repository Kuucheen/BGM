package io.github.kuucheen.bettergithub.feature.copilot.shared

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

/**
 * What GitHub asks for before it answers. A missing permission often looks like "Not Found" or "Must have admin rights",
 * so requests are wrapped with [needing], which tells the user what would really help.
 *
 * [scopes] are the OAuth scopes of which one is needed, the smallest first. [permission] is the name of the matching
 * permission of fine-grained tokens, if there is one. [hint] says in plain words what else can be in the way.
 */
internal class Requirement(
    private val purpose: String,
    private val scopes: List<String>,
    private val permission: String?,
    private val hint: String,
) {
    /** [granted] are the scopes of the current token, or null when it has none because it is fine-grained. */
    fun explain(error: GitHubException, granted: Set<String>?): GitHubException = when {
        error !is GitHubException.Forbidden && error !is GitHubException.NotFound -> error
        granted != null && scopes.none { it in granted } ->
            GitHubException.Forbidden("Your sign-in doesn't let the app $purpose yet.", setOf(scopes.first()))
        else -> {
            val reasons = listOfNotNull(
                hint,
                permission?.takeIf { granted == null }?.let { "A fine-grained token also needs the permission \"$it\"." },
                error.message.takeIf { error is GitHubException.Forbidden }?.let { "GitHub says: $it" },
            ).joinToString("\n\n")
            if (error is GitHubException.Forbidden) GitHubException.Forbidden(reasons) else GitHubException.NotFound(reasons)
        }
    }

    companion object {
        private const val COPILOT_HINT = "Copilot's cloud agent needs a paid Copilot plan, and the owner of a repository can turn it off."

        val ReadTasks = Requirement("see Copilot's tasks", listOf("repo"), "Agent tasks (read)", COPILOT_HINT)
        val ReadTask = Requirement(
            "see Copilot's tasks",
            listOf("repo"),
            "Agent tasks (read)",
            "The task was deleted, or it belongs to a repository you can't see.",
        )
        val StartTasks = Requirement(
            "start Copilot tasks",
            listOf("repo"),
            "Agent tasks (write)",
            "GitHub only lets apps start tasks with Copilot Business or Copilot Enterprise. " +
                "With another plan you can start this task on github.com.",
        )

        private const val AUTOMATION_HINT =
            "Automations need a paid Copilot plan. They also have to be allowed for the repository, " +
                "which GitHub doesn't offer for every public one."

        val ReadAutomations = Requirement("see automations", listOf("repo"), "Agent tasks (read)", AUTOMATION_HINT)
        val ChangeAutomations = Requirement("change automations", listOf("repo"), "Agent tasks (write)", AUTOMATION_HINT)

        val Codespaces = Requirement(
            "use your codespaces",
            listOf("codespace"),
            "Codespaces",
            "Codespaces may be turned off for this repository or organization.",
        )
        val CodespaceSecrets = Requirement(
            "see your Codespaces secrets",
            listOf("codespace:secrets", "codespace"),
            "Codespaces user secrets",
            "You need access to Codespaces for this.",
        )
        val OrganizationCodespaces = Requirement(
            "see the codespaces of an organization",
            listOf("admin:org"),
            "Organization codespaces",
            "Only owners of an organization can see and stop the codespaces of its members.",
        )

        fun readSpaces(isOrg: Boolean) = Requirement(
            "see Copilot Spaces",
            if (isOrg) listOf("read:org", "write:org", "admin:org") else listOf("read:user", "user"),
            if (isOrg) "Copilot Spaces (organization)" else "Copilot Spaces",
            "Either there is nothing here, or it wasn't shared with you. An organization can also turn Copilot Spaces off.",
        )

        fun changeSpaces(isOrg: Boolean) = Requirement(
            "change Copilot Spaces",
            if (isOrg) listOf("write:org", "admin:org") else listOf("user"),
            if (isOrg) "Copilot Spaces (organization)" else "Copilot Spaces",
            "Only people with the Editor or Admin role can change this Space.",
        )
    }
}

internal suspend fun <T> GitHubClient.needing(requirement: Requirement, block: suspend GitHubClient.() -> T): T = try {
    block()
} catch (e: GitHubException) {
    throw requirement.explain(e, scopes.value)
}

internal fun <T> GitHubClient.needing(requirement: Requirement, flow: Flow<T>): Flow<T> =
    flow.catch { throw if (it is GitHubException) requirement.explain(it, scopes.value) else it }
