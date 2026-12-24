package io.github.kuucheen.bettergithub.feature.repo.activity

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.repo.overview.RepoRef
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
enum class ActivityType(val title: String, val parameter: String) {
    @SerialName("push") Push("Direct pushes", "push"),
    @SerialName("pr_merge") PullMerge("Pull request merges", "pr_merge"),
    @SerialName("merge_queue_merge") QueueMerge("Merge queue merges", "merge_queue_merge"),
    @SerialName("force_push") ForcePush("Force pushes", "force_push"),
    @SerialName("branch_creation") BranchCreation("Branch creations", "branch_creation"),
    @SerialName("branch_deletion") BranchDeletion("Branch deletions", "branch_deletion"),
}

enum class ActivityPeriod(val title: String, val parameter: String?) {
    All("All time", null),
    Day("Last 24 hours", "day"),
    Week("Last 7 days", "week"),
    Month("Last 30 days", "month"),
    Quarter("Last quarter", "quarter"),
    Year("Last year", "year"),
}

@Serializable
data class ActivityActor(val login: String, val avatarUrl: String)

/** One change to a branch. [before] and [after] are the commits it pointed to; all zeros stand for "didn't exist". */
@Serializable
data class ActivityEntry(
    val id: Long,
    val before: String,
    val after: String,
    val ref: String,
    val timestamp: Instant,
    val activityType: ActivityType = ActivityType.Push,
    val actor: ActivityActor? = null,
) {
    val branch: String get() = ref.removePrefix("refs/heads/")
}

data class ActivityFilter(
    val type: ActivityType? = null,
    val period: ActivityPeriod = ActivityPeriod.All,
    val actor: ActivityActor? = null,
    val branch: RepoRef? = null,
)

class ActivityModel(repo: RepoId, github: GitHubClient) : ScreenModel() {
    private val _filter = MutableStateFlow(ActivityFilter())
    val filter: StateFlow<ActivityFilter> = _filter.asStateFlow()

    val entries: Pager<ActivityEntry> = pager(ActivityEntry::id) { cursor ->
        val filter = filter.value
        github.getPage<ActivityEntry>(
            "/repos/$repo/activity", cursor,
            "activity_type" to filter.type?.parameter,
            "time_period" to filter.period.parameter,
            "actor" to filter.actor?.login,
            "ref" to filter.branch?.qualifiedName,
        )
    }

    init {
        viewModelScope.launch { filter.drop(1).collect { entries.refresh(clear = true) } }
    }

    fun change(change: (ActivityFilter) -> ActivityFilter) = _filter.update(change)
}
