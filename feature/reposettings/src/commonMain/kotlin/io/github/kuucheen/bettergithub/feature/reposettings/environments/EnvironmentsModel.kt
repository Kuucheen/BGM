package io.github.kuucheen.bettergithub.feature.reposettings.environments

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.feature.reposettings.Actor
import io.github.kuucheen.bettergithub.feature.reposettings.ActorKind
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.allPages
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
    val canAdminsBypass: Boolean? = null,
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
    /** Null if GitHub didn't tell. */
    val adminsCanBypass: Boolean? = null,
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

    /** Whether GitHub saved these rules when it answers with [saved]. */
    fun wereSavedAs(saved: EnvironmentRules): Boolean =
        waitMinutes == saved.waitMinutes && refs == saved.refs && adminsCanBypass == saved.adminsCanBypass &&
            reviewers.map { it.kind to it.databaseId }.toSet() == saved.reviewers.map { it.kind to it.databaseId }.toSet() &&
            (reviewers.isEmpty() || preventsSelfReview == saved.preventsSelfReview)

    /** What gets less safe with [new] rules, in words for the question that is asked before, or null if nothing does. */
    fun weakening(new: EnvironmentRules): String? = when {
        new.reviewers.isEmpty() && reviewers.isNotEmpty() -> "Deployments will no longer need an approval."
        !new.reviewers.containsAll(reviewers) ->
            "${(reviewers - new.reviewers.toSet()).joinToString { it.name }} will no longer be asked to approve deployments."
        new.waitMinutes < waitMinutes -> "Deployments will start sooner after they were requested."
        preventsSelfReview && !new.preventsSelfReview -> "People will be able to approve deployments they started themselves."
        adminsCanBypass == false && new.adminsCanBypass == true -> "Administrators will be able to deploy without waiting or an approval."
        refs != DeployableRefs.All && new.refs == DeployableRefs.All -> "Every branch and tag will be able to deploy to this environment."
        refs == DeployableRefs.Selected && new.refs == DeployableRefs.Protected ->
            "Every protected branch will be able to deploy, and the name patterns will no longer count."
        else -> null
    }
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
        allPages { github.getPage<RefPattern>("$path/deployment-branch-policies", it, itemsKey = "branch_policies", perPage = 100) }
    }

    fun change(change: EnvironmentRules.() -> EnvironmentRules) {
        val old = rules.state.value.valueOrNull ?: return
        val new = old.change()
        rules.change("rules", old, new, { it }) {
            github.put<Unit>(path, new.toBody())
            // GitHub's documentation doesn't mention all of what is sent, so it is checked rather than taken for granted.
            rules.reload()
            val saved = rules.state.value.valueOrNull
            if (saved != null && !new.wereSavedAs(saved)) {
                showMessage("GitHub saved something else than what was sent. Check the rules of this environment.")
            }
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
