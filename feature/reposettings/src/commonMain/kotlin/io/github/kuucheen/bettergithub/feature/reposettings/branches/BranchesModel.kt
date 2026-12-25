package io.github.kuucheen.bettergithub.feature.reposettings.branches

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.reposettings.Form
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.CreateProtectionRuleMutation
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.DeleteProtectionRuleMutation
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.RepositoryKindQuery
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.ProtectionRuleQuery
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.ProtectionRulesQuery
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.RecentChecksQuery
import io.github.kuucheen.bettergithub.feature.reposettings.graphql.UpdateProtectionRuleMutation
import io.github.kuucheen.bettergithub.feature.reposettings.toActor
import kotlinx.coroutines.flow.map
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

data class ProtectedBranches(val ruleId: String, val pattern: String, val matches: Int)

class BranchesModel(repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    val rules: Loader<List<ProtectedBranches>> = loader {
        github.cachedQuery(ProtectionRulesQuery(repo.owner, repo.name)).map { cached ->
            val repository = cached.value.repository ?: throw GitHubException.NotFound()
            val rules = repository.branchProtectionRules.nodes.orEmpty().filterNotNull()
            Cached(rules.map { ProtectedBranches(it.id, it.pattern, it.matchingRefs.totalCount) }, cached.isFresh)
        }
    }

    fun delete(rule: ProtectedBranches) {
        val before = rules.state.value.valueOrNull ?: return
        rules.change("delete:${rule.ruleId}", before, before - rule, { it }) { github.mutate(DeleteProtectionRuleMutation(rule.ruleId)) }
    }
}

/** Creates a rule if [ruleId] is null, or changes that one. */
class ProtectionRuleModel(private val repo: RepoId, private val ruleId: String?, private val github: GitHubClient) : SettingsModel() {
    val form: Loader<Form<ProtectionRule>> = freshLoader {
        val rule = if (ruleId == null) {
            ProtectionRule()
        } else {
            github.query(ProtectionRuleQuery(ruleId)).node?.protectionRuleFields?.toRule() ?: throw GitHubException.NotFound()
        }
        Form(rule, rule)
    }

    fun edit(change: ProtectionRule.() -> ProtectionRule) = form.update { it.copy(draft = it.draft.change()) }

    fun save(rule: ProtectionRule) {
        action(SAVE) {
            if (ruleId == null) {
                val repository = github.query(RepositoryKindQuery(repo.owner, repo.name)).repository ?: throw GitHubException.NotFound()
                github.mutate(CreateProtectionRuleMutation(rule.toCreateInput(repository.id)))
            } else {
                github.mutate(UpdateProtectionRuleMutation(rule.toUpdateInput(ruleId)))
            }
            close()
        }
    }

    fun delete() {
        action(DELETE) {
            github.mutate(DeleteProtectionRuleMutation(ruleId ?: return@action))
            close()
        }
    }

    companion object {
        const val SAVE = "save"
        const val DELETE = "delete"
    }
}

/** Knows whether options exist that need teams or named people, which are only for organizations. */
class RepositoryKindModel(repo: RepoId, github: GitHubClient) : ScreenModel() {
    val isInOrganization: Loader<Boolean> = loader {
        github.cachedQuery(RepositoryKindQuery(repo.owner, repo.name)).map {
            Cached(
                it.value.repository?.isInOrganization == true, it.isFresh,
            )
        }
    }
}

@Composable
internal fun rememberIsInOrganization(repo: RepoId, model: RepositoryKindModel = koinViewModel { parametersOf(repo) }): Boolean {
    val state by model.isInOrganization.state.collectAsStateWithLifecycle()
    return state.valueOrNull == true
}

/** What can be required before merging, because it exists in the repository. */
data class Requirements(val checks: List<StatusCheck>, val environments: List<String>)

class RequirementsModel(repo: RepoId, github: GitHubClient) : ScreenModel() {
    val available: Loader<Requirements> = freshLoader {
        val repository = github.query(RecentChecksQuery(repo.owner, repo.name)).repository
        val contexts = repository?.defaultBranchRef?.target?.onCommit?.statusCheckRollup?.contexts?.nodes.orEmpty()
        Requirements(
            checks = contexts.mapNotNull { node ->
                node?.onCheckRun?.let { StatusCheck(
                    it.name, it.checkSuite?.app?.appActor?.toActor(),
                ) } ?: node?.onStatusContext?.let { StatusCheck(it.context) }
            }.distinct().sortedBy { it.context.lowercase() },
            environments = repository?.environments?.nodes.orEmpty().mapNotNull { it?.name },
        )
    }
}
