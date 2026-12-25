package io.github.kuucheen.bettergithub.feature.reposettings.environments

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.feature.reposettings.Actor
import io.github.kuucheen.bettergithub.feature.reposettings.ActorKind
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.inPath
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

@Serializable
data class BranchPolicy(val protectedBranches: Boolean, val customBranchPolicies: Boolean)

@Serializable
data class Reviewer(val type: String, val reviewer: ReviewerDetails)

@Serializable
data class ReviewerDetails(
    val id: Long,
    val nodeId: String,
    val login: String? = null,
    val name: String? = null,
    val slug: String? = null,
    val avatarUrl: String? = null,
)

@Serializable
data class EnvironmentRule(
    val type: String,
    val waitTimer: Int = 0,
    val preventSelfReview: Boolean = false,
    val reviewers: List<Reviewer> = emptyList(),
)

@Serializable
data class EnvironmentResponse(
    val name: String,
    val canAdminsBypass: Boolean = true,
    val protectionRules: List<EnvironmentRule> = emptyList(),
    val deploymentBranchPolicy: BranchPolicy? = null,
)

enum class DeployableRefs(val title: String, val description: String) {
    All("No restriction", "Any branch or tag can deploy to this environment"),
    Protected("Protected branches only", "Limit to branches with protection rules"),
    Selected("Selected branches and tags", "Limit to names that match the patterns below"),
}

/** The settings of an environment that GitHub only takes all at once: what is missing from a request is reset. */
data class EnvironmentRules(
    val name: String,
    val waitMinutes: Int = 0,
    val preventsSelfReview: Boolean = false,
    val reviewers: List<Actor> = emptyList(),
    val adminsCanBypass: Boolean = true,
    val refs: DeployableRefs = DeployableRefs.All,
) {
    fun toBody(): JsonObject = jsonBody(
        "wait_timer" to waitMinutes,
        "prevent_self_review" to preventsSelfReview,
        "reviewers" to reviewers.map { jsonBody("type" to if (it.kind == ActorKind.Team) "Team" else "User", "id" to it.databaseId) },
        "can_admins_bypass" to adminsCanBypass,
        "deployment_branch_policy" to when (refs) {
            DeployableRefs.All -> JsonNull
            DeployableRefs.Protected -> jsonBody("protected_branches" to true, "custom_branch_policies" to false)
            DeployableRefs.Selected -> jsonBody("protected_branches" to false, "custom_branch_policies" to true)
        },
    )
}

internal fun EnvironmentResponse.toRules(): EnvironmentRules {
    val review = protectionRules.firstOrNull { it.type == "required_reviewers" }
    return EnvironmentRules(
        name = name,
        waitMinutes = protectionRules.firstOrNull { it.type == "wait_timer" }?.waitTimer ?: 0,
        preventsSelfReview = review?.preventSelfReview ?: false,
        reviewers = review?.reviewers.orEmpty().map { (type, reviewer) ->
            val handle = reviewer.login ?: reviewer.slug.orEmpty()
            Actor(
                if (type == "Team") ActorKind.Team else ActorKind.Person, reviewer.nodeId, reviewer.id, handle, reviewer.name ?: handle,
                reviewer.avatarUrl,
            )
        },
        adminsCanBypass = canAdminsBypass,
        refs = when (deploymentBranchPolicy) {
            null -> DeployableRefs.All
            else -> if (deploymentBranchPolicy.protectedBranches) DeployableRefs.Protected else DeployableRefs.Selected
        },
    )
}

@Serializable
data class RefPattern(val id: Long, val name: String, val type: String = "branch")

class EnvironmentsModel(repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/environments"

    val environments: Pager<EnvironmentResponse> = pager(EnvironmentResponse::name) { github.getPage(path, it, itemsKey = "environments") }

    /** Creating one that exists already would reset its rules, so that is refused. */
    fun create(name: String, onCreated: () -> Unit) {
        action {
            if (github.check("$path/${name.inPath}")) {
                showMessage("There is an environment called $name already.")
            } else {
                github.put<Unit>("$path/${name.inPath}")
                onCreated()
            }
        }
    }

    fun delete(environment: EnvironmentResponse) {
        val before = environments.state.value.items
        environments.update { it - environment }
        action("delete:${environment.name}", onError = { environments.update { before } }) {
            github.delete("$path/${environment.name.inPath}")
        }
    }
}

class EnvironmentModel(repo: RepoId, name: String, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/environments/${name.inPath}"

    val rules: Loader<EnvironmentRules> = freshLoader { github.get<EnvironmentResponse>(path).toRules() }

    /** The names that may deploy while [DeployableRefs.Selected] is on. */
    val patterns: Loader<List<RefPattern>> = freshLoader {
        github.getPage<RefPattern>("$path/deployment-branch-policies", null, itemsKey = "branch_policies", perPage = 100).items
    }

    fun change(change: EnvironmentRules.() -> EnvironmentRules) {
        val old = rules.state.value.valueOrNull ?: return
        val new = old.change()
        rules.change("rules", old, new, { it }) {
            github.put<Unit>(path, new.toBody())
            if (new.refs != old.refs) patterns.refresh()
        }
    }

    fun addPattern(name: String, isTag: Boolean) {
        action("pattern") {
            val added = github.post<RefPattern>(
                "$path/deployment-branch-policies", jsonBody("name" to name, "type" to if (isTag) "tag" else "branch"),
            )
            patterns.update { it + added }
        }
    }

    fun remove(pattern: RefPattern) {
        val before = patterns.state.value.valueOrNull ?: return
        patterns.change("pattern:${pattern.id}", before, before - pattern, { it }) {
            github.delete("$path/deployment-branch-policies/${pattern.id}")
        }
    }
}
