package io.github.kuucheen.bettergithub.feature.auth

import io.github.kuucheen.bettergithub.core.network.GitHubHost

/**
 * A permission of an OAuth or classic personal access token, and the [purpose] the app needs it for.
 *
 * [includedIn] names a scope that grants the same. [cloudOnly] ones don't exist on GitHub Enterprise Server.
 */
internal class AccessScope(val name: String, val purpose: String, val includedIn: String? = null, val cloudOnly: Boolean = false)

private val allScopes = listOf(
    AccessScope("repo", "Repositories: code, issues, pull requests, settings"),
    AccessScope("workflow", "Editing GitHub Actions workflow files"),
    AccessScope("notifications", "Your inbox and the repositories you watch"),
    AccessScope("user", "Your profile, emails, follows, blocked users and billing"),
    AccessScope("admin:org", "Organizations: members, teams, invitations, settings"),
    AccessScope("gist", "Creating and editing gists"),
    AccessScope("project", "Project boards"),
    AccessScope("write:packages", "Packages and restoring their versions"),
    AccessScope("delete:packages", "Deleting packages"),
    AccessScope("delete_repo", "Deleting repositories"),
    AccessScope("admin:org_hook", "Webhooks of organizations"),
    AccessScope("admin:public_key", "SSH keys for Git access"),
    AccessScope("admin:ssh_signing_key", "SSH keys that sign commits"),
    AccessScope("admin:gpg_key", "GPG keys that sign commits"),
    AccessScope("admin:repo_hook", "Webhooks of repositories", includedIn = "repo"),
    AccessScope("codespace", "Codespaces", cloudOnly = true),
    AccessScope("read:audit_log", "Audit logs of organizations"),
    AccessScope("copilot", "Copilot settings", cloudOnly = true),
)

private val GitHubHost.isCloud get() = this == GitHubHost.GitHubCom || name.endsWith(".ghe.com")

/** Everything the app can make use of on this host. */
internal fun GitHubHost.scopes(): List<AccessScope> = allScopes.filter { isCloud || !it.cloudOnly }

internal fun GitHubHost.missingScopes(granted: Set<String>): List<AccessScope> =
    scopes().filter { it.name !in granted && (it.includedIn == null || it.includedIn !in granted) }

/** The page for creating a classic token, with everything the app needs already ticked. */
internal fun GitHubHost.newTokenUrl(): String =
    "$webUrl/settings/tokens/new?scopes=${scopes().joinToString(",") { it.name }}&description=Better%20GitHub%20Mobile"
