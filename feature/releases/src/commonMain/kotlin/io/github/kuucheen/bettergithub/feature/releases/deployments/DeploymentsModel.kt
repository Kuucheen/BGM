package io.github.kuucheen.bettergithub.feature.releases.deployments

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.DeploymentState
import io.github.kuucheen.bettergithub.core.network.graphql.type.DeploymentStatusState
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.releases.graphql.DeploymentHistoryQuery
import io.github.kuucheen.bettergithub.feature.releases.graphql.DeploymentsQuery
import io.github.kuucheen.bettergithub.feature.releases.graphql.EnvironmentsQuery
import io.github.kuucheen.bettergithub.feature.releases.releases.Person
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.time.Instant

/** The states of deployments and of their single steps, which GitHub names almost the same. */
enum class DeployState(val title: String) {
    Active("Active"),
    Success("Succeeded"),
    Failure("Failed"),
    InProgress("In progress"),
    Waiting("Waiting"),
    Inactive("Inactive"),
}

internal fun DeploymentState?.toState(): DeployState = when (this) {
    DeploymentState.ACTIVE -> DeployState.Active
    DeploymentState.SUCCESS -> DeployState.Success
    DeploymentState.ERROR, DeploymentState.FAILURE -> DeployState.Failure
    DeploymentState.IN_PROGRESS -> DeployState.InProgress
    DeploymentState.PENDING, DeploymentState.QUEUED, DeploymentState.WAITING -> DeployState.Waiting
    else -> DeployState.Inactive
}

internal fun DeploymentStatusState.toState(): DeployState = when (this) {
    DeploymentStatusState.SUCCESS -> DeployState.Success
    DeploymentStatusState.ERROR, DeploymentStatusState.FAILURE -> DeployState.Failure
    DeploymentStatusState.IN_PROGRESS -> DeployState.InProgress
    DeploymentStatusState.PENDING, DeploymentStatusState.QUEUED, DeploymentStatusState.WAITING -> DeployState.Waiting
    else -> DeployState.Inactive
}

/** A place a repository is deployed to, with its most recent finished deployment. */
data class EnvironmentInfo(val name: String, val state: DeployState?, val date: Instant?, val url: String?)

data class DeploymentInfo(
    val id: String,
    val environment: String,
    val state: DeployState,
    val title: String,
    val commit: String,
    val branch: String?,
    val creator: Person,
    val date: Instant,
    val url: String?,
    val logUrl: String?,
)

data class DeploymentStep(
    val id: String,
    val state: DeployState,
    val description: String?,
    val date: Instant,
    val creator: String?,
    val logUrl: String?,
)

class DeploymentsModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    /** The most recently used first. */
    val environments: Loader<List<EnvironmentInfo>> = freshLoader {
        val repository = github.query(EnvironmentsQuery(repo.owner, repo.name)).repository ?: throw GitHubException.NotFound()
        repository.environments.nodes.orEmpty().filterNotNull().map { environment ->
            val latest = environment.latestCompletedDeployment
            EnvironmentInfo(
                environment.name, latest?.state?.toState(), latest?.createdAt, latest?.latestStatus?.environmentUrl?.ifBlank { null },
            )
        }.sortedByDescending { it.date ?: Instant.DISTANT_PAST }
    }

    private val _environment = MutableStateFlow<String?>(null)

    /** Only deployments to this environment are shown. Null shows all. */
    val environment: StateFlow<String?> = _environment.asStateFlow()

    val deployments: Pager<DeploymentInfo> = pager(DeploymentInfo::id) { cursor ->
        val query = DeploymentsQuery(repo.owner, repo.name, environment.value?.let(::listOf), cursor)
        val page = github.query(query).repository?.deployments ?: throw GitHubException.NotFound()
        Page(
            page.nodes.orEmpty().mapNotNull { it?.toInfo() }, page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage }, page.totalCount,
        )
    }

    private val histories = mutableMapOf<String, Loader<List<DeploymentStep>>>()

    init {
        viewModelScope.launch { environment.drop(1).collect { deployments.refresh(clear = true) } }
    }

    fun show(environment: String?) {
        _environment.value = environment
    }

    /** Everything that happened to a deployment, newest first. */
    fun history(id: String): Loader<List<DeploymentStep>> = histories.getOrPut(id) {
        freshLoader {
            val statuses = github.query(DeploymentHistoryQuery(id)).node?.onDeployment?.statuses?.nodes.orEmpty().filterNotNull()
            statuses.map {
                DeploymentStep(
                    it.id, it.state.toState(), it.description?.ifBlank { null }, it.createdAt, it.creator.login, it.logUrl?.ifBlank { null },
                )
            }
                .sortedByDescending { it.date }
        }
    }

    private fun DeploymentsQuery.Node.toInfo() = DeploymentInfo(
        id = id,
        environment = environment ?: "production",
        state = state.toState(),
        title = description?.ifBlank { null } ?: commit?.messageHeadline ?: commitOid.take(7),
        commit = commitOid,
        branch = ref?.name,
        creator = Person(creator.login, creator.avatarUrl),
        date = createdAt,
        url = latestStatus?.environmentUrl?.ifBlank { null },
        logUrl = latestStatus?.logUrl?.ifBlank { null },
    )
}
