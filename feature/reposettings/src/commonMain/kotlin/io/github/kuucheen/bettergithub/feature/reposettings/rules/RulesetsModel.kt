package io.github.kuucheen.bettergithub.feature.reposettings.rules

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.reposettings.Actor
import io.github.kuucheen.bettergithub.feature.reposettings.ActorKind
import io.github.kuucheen.bettergithub.feature.reposettings.Form
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.branches.toActor
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.RulesetBypassNamesQuery
import io.github.kuucheen.bettergithub.feature.reposettings.optional

class RulesetsModel(repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/rulesets"

    val rulesets: Loader<List<RulesetSummary>> = loader { github.cachedGet(path, "per_page" to 100) }

    /** Sends the whole ruleset again, so that nothing but its enforcement can change. */
    fun setEnforcement(ruleset: RulesetSummary, new: Enforcement) = rulesets.change(
        "enforcement:${ruleset.id}", ruleset.enforcement, new.api,
        { value -> map { if (it.id == ruleset.id) it.copy(enforcement = value) else it } },
    ) {
        val current = github.get<Ruleset>("$path/${ruleset.id}")
        github.put<Unit>("$path/${ruleset.id}", current.copy(enforcement = new.api).toBody())
    }

    fun delete(ruleset: RulesetSummary) {
        val before = rulesets.state.value.valueOrNull ?: return
        rulesets.change("delete:${ruleset.id}", before, before - ruleset, { it }) { github.delete("$path/${ruleset.id}") }
    }
}

/** Shows and changes the ruleset with [id], or creates one for [newTarget]. */
class RulesetModel(
    private val repo: RepoId, private val id: Long?, newTarget: RulesetTarget, private val github: GitHubClient,
) : SettingsModel() {
    private val path = "/repos/$repo/rulesets"

    val form: Loader<Form<Ruleset>> = freshLoader {
        val ruleset = if (id == null) Ruleset.new(newTarget) else github.get("$path/$id")
        Form(ruleset, ruleset)
    }

    /** Names of the people, teams and apps that may bypass the ruleset, by their type and number. */
    val names: Loader<Map<Pair<String, Long?>, String>> = freshLoader { if (id == null) emptyMap() else optional { loadNames(
        id,
    ) }.orEmpty() }

    fun edit(change: Ruleset.() -> Ruleset) = form.update { it.copy(draft = it.draft.change()) }

    fun addBypass(actor: Actor) {
        val entry = BypassActor(actor.databaseId ?: return, actor.kind.bypassType)
        names.update { it + (entry.key to actor.name) }
        addBypass(entry)
    }

    fun addBypass(entry: BypassActor) = edit {
        if (bypassActors.orEmpty().any { it.key == entry.key }) this else copy(bypassActors = bypassActors.orEmpty() + entry)
    }

    fun save(ruleset: Ruleset) {
        action(SAVE) {
            if (id == null) github.post<Unit>(path, ruleset.toBody()) else github.put<Unit>("$path/$id", ruleset.toBody())
            close()
        }
    }

    fun delete() {
        action(DELETE) {
            github.delete("$path/${id ?: return@action}")
            close()
        }
    }

    private suspend fun loadNames(id: Long): Map<Pair<String, Long?>, String> {
        val actors = github.query(
            RulesetBypassNamesQuery(repo.owner, repo.name, id.toInt()),
        ).repository?.ruleset?.bypassActors?.nodes.orEmpty()
        return actors.filterNotNull().mapNotNull { node ->
            val role = node.repositoryRoleName
            val actor = node.actor?.bypassActors?.toActor()
            when {
                role != null -> (REPOSITORY_ROLE to node.repositoryRoleDatabaseId?.toLong()) to role.replaceFirstChar(Char::uppercase)
                actor != null -> (actor.kind.bypassType to actor.databaseId) to actor.name
                else -> null
            }
        }.toMap()
    }

    companion object {
        const val SAVE = "save"
        const val DELETE = "delete"
        const val REPOSITORY_ROLE = "RepositoryRole"
    }
}

private val ActorKind.bypassType: String
    get() = when (this) {
        ActorKind.Person -> "User"
        ActorKind.Team -> "Team"
        ActorKind.App -> "Integration"
    }

/** Exceptions that every repository offers. The numbers are those of GitHub's built-in roles. */
enum class BuiltInBypass(val title: String, val actor: BypassActor, val onlyInOrganizations: Boolean = false) {
    OrganizationAdmin("Organization admin", BypassActor(1, "OrganizationAdmin"), onlyInOrganizations = true),
    Admin("Repository admin", BypassActor(5, RulesetModel.REPOSITORY_ROLE)),
    Maintain("Maintain", BypassActor(2, RulesetModel.REPOSITORY_ROLE), onlyInOrganizations = true),
    Write("Write", BypassActor(4, RulesetModel.REPOSITORY_ROLE)),
    DeployKeys("Deploy keys", BypassActor(null, "DeployKey")),
}

internal fun BypassActor.title(names: Map<Pair<String, Long?>, String>): String =
    BuiltInBypass.entries.firstOrNull { it.actor.actorType == actorType && (it.actor.actorId == actorId || actorId == null) }?.title
        ?: names[key] ?: "$actorType ${actorId ?: ""}".trim()
