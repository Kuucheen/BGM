package io.github.kuucheen.bettergithub.feature.reposettings.secrets

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.inPath
import io.github.kuucheen.bettergithub.feature.reposettings.optional
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/**
 * A place that keeps secrets, or variables. [path] is its address below the repository in the REST API and
 * [inheritedPath] the one of what the organization shares with the repository.
 */
data class SecretStore(val path: String, val holdsVariables: Boolean, val purpose: String, val inheritedPath: String? = null) {
    val itemsKey get() = if (holdsVariables) "variables" else "secrets"

    companion object {
        val ActionsSecrets = SecretStore("actions/secrets", false, "GitHub Actions", "actions/organization-secrets")
        val ActionsVariables = SecretStore("actions/variables", true, "GitHub Actions", "actions/organization-variables")
        val Dependabot = SecretStore("dependabot/secrets", false, "Dependabot")
        val AgentsSecrets = SecretStore("agents/secrets", false, "Copilot agents", "agents/organization-secrets")
        val AgentsVariables = SecretStore("agents/variables", true, "Copilot agents", "agents/organization-variables")
        val Codespaces = SecretStore("codespaces/secrets", false, "Codespaces")

        fun ofEnvironment(name: String, variables: Boolean) =
            SecretStore("environments/${name.inPath}/${if (variables) "variables" else "secrets"}", variables, "the environment $name")
    }
}

/** A secret or variable. GitHub never tells the [value] of secrets. */
@Serializable
data class SecretEntry(val name: String, val updatedAt: Instant, val value: String? = null)

class SecretsModel(repo: RepoId, private val store: SecretStore, private val github: GitHubClient) : SettingsModel() {
    private val base = "/repos/$repo"
    private val path = "$base/${store.path}"

    val entries: Pager<SecretEntry> = pager(SecretEntry::name) { cursor -> github.getPage(path, cursor, itemsKey = store.itemsKey) }

    val inherited: Loader<List<SecretEntry>> = freshLoader {
        val shared = store.inheritedPath ?: return@freshLoader emptyList()
        optional { github.getPage<SecretEntry>("$base/$shared", null, itemsKey = store.itemsKey).items }.orEmpty()
    }

    /** Stores a secret under [name], replacing the one that may be there. The value leaves the device encrypted only. */
    fun saveSecret(name: String, value: String) {
        action(SAVE) {
            val key = github.get<PublicKey>("$path/public-key")
            github.put<Unit>("$path/${name.inPath}", jsonBody("encrypted_value" to encryptSecret(value, key), "key_id" to key.keyId))
            entries.refresh()
            showMessage("Secret $name saved.")
        }
    }

    fun createVariable(name: String, value: String) {
        action(SAVE) {
            github.post<Unit>(path, jsonBody("name" to name, "value" to value))
            entries.refresh()
        }
    }

    fun changeVariable(old: SecretEntry, name: String, value: String) {
        action(SAVE) {
            github.patch<Unit>("$path/${old.name.inPath}", jsonBody("name" to name, "value" to value))
            entries.refresh()
        }
    }

    fun delete(entry: SecretEntry) {
        val before = entries.state.value.items
        entries.update { it - entry }
        action("delete:${entry.name}", onError = { entries.update { before } }) { github.delete("$path/${entry.name.inPath}") }
    }

    companion object {
        const val SAVE = "save"
    }
}

/** Why [name] can't be used, or null if it can. GitHub stores names in capitals. */
internal fun nameProblem(name: String): String? = when {
    name.isEmpty() -> null
    name.first().isDigit() -> "Names can't start with a number."
    name.any { it !in 'A'..'Z' && it !in '0'..'9' && it != '_' } -> "Only letters, numbers and underscores are allowed."
    name.startsWith("GITHUB_") -> "Names can't start with GITHUB_."
    else -> null
}
