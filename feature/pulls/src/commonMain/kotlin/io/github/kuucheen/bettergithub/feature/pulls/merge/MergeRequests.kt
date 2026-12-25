package io.github.kuucheen.bettergithub.feature.pulls.merge

import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.EnablePullRequestAutoMergeInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.MergePullRequestInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestBranchUpdateMethod
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestMergeMethod
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.feature.pulls.graphql.ClosePullMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.ConvertToDraftMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.DeleteBranchMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.DequeuePullMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.DisableAutoMergeMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.EnableAutoMergeMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.EnqueuePullMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.MarkReadyForReviewMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.MergePullMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.ReopenPullMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.RestoreBranchMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.RevertPullMutation
import io.github.kuucheen.bettergithub.feature.pulls.graphql.UpdatePullBranchMutation
import io.ktor.client.request.get
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.put

/** How the user wants to merge. A null [text] or [email] leaves the decision to GitHub. */
data class MergeChoice(val method: PullRequestMergeMethod, val text: CommitText?, val email: String?)

@Serializable
private class MergeResult(val status: String, val details: Details? = null) {
    @Serializable
    class Details(val message: String? = null, val uuid: String? = null)
}

/** The requests that merge a pull request and change its branches. */
class MergeRequests(private val repo: RepoId, private val number: Int, private val github: GitHubClient) {

    suspend fun merge(status: MergeStatus, choice: MergeChoice, bypassRules: Boolean) {
        // Only this endpoint can merge stacks and skip requirements, but it doesn't let the user choose an email address.
        if (status.isStacked || bypassRules) mergeInBackground(status, choice, bypassRules) else mergeNow(status, choice)
    }

    private suspend fun mergeNow(status: MergeStatus, choice: MergeChoice) {
        github.mutate(
            MergePullMutation(
                MergePullRequestInput(
                    pullRequestId = status.pullId,
                    mergeMethod = Optional.present(choice.method),
                    commitHeadline = Optional.presentIfNotNull(choice.text?.title),
                    commitBody = Optional.presentIfNotNull(choice.text?.body),
                    authorEmail = Optional.presentIfNotNull(choice.email),
                    expectedHeadOid = Optional.present(status.headSha),
                ),
            ),
        )
    }

    private suspend fun mergeInBackground(status: MergeStatus, choice: MergeChoice, bypassRules: Boolean) {
        val path = "/repos/$repo/pulls/$number/merge-async"
        var result = github.put<MergeResult>(
            path,
            jsonBody(
                "merge_method" to choice.method.name.lowercase(),
                "commit_title" to choice.text?.title,
                "commit_message" to choice.text?.body,
                "sha" to status.headSha,
                "merge_action" to if (bypassRules) "direct_merge" else "default",
                "bypass_rules" to bypassRules,
            ),
        )
        val uuid = result.details?.uuid
        var attempts = 0
        while (result.status == "pending" && uuid != null && attempts++ < MAX_POLLS) {
            delay(2.seconds)
            result = github.get("$path/$uuid")
        }
        if (result.status == "failed") {
            throw GitHubException.Validation(result.details?.message ?: "GitHub could not merge this pull request.")
        }
    }

    suspend fun enableAutoMerge(status: MergeStatus, choice: MergeChoice) {
        github.mutate(
            EnableAutoMergeMutation(
                EnablePullRequestAutoMergeInput(
                    pullRequestId = status.pullId,
                    mergeMethod = Optional.present(choice.method),
                    commitHeadline = Optional.presentIfNotNull(choice.text?.title),
                    commitBody = Optional.presentIfNotNull(choice.text?.body),
                    authorEmail = Optional.presentIfNotNull(choice.email),
                    expectedHeadOid = Optional.present(status.headSha),
                ),
            ),
        )
    }

    suspend fun disableAutoMerge(pullId: String) {
        github.mutate(DisableAutoMergeMutation(pullId))
    }

    suspend fun enqueue(status: MergeStatus, jump: Boolean) {
        github.mutate(EnqueuePullMutation(status.pullId, jump, status.headSha))
    }

    suspend fun dequeue(pullId: String) {
        github.mutate(DequeuePullMutation(pullId))
    }

    suspend fun updateBranch(status: MergeStatus, method: PullRequestBranchUpdateMethod) {
        github.mutate(UpdatePullBranchMutation(status.pullId, method, status.headSha))
    }

    suspend fun setDraft(pullId: String, draft: Boolean) {
        github.mutate(if (draft) ConvertToDraftMutation(pullId) else MarkReadyForReviewMutation(pullId))
    }

    suspend fun close(pullId: String) {
        github.mutate(ClosePullMutation(pullId))
    }

    suspend fun reopen(pullId: String) {
        github.mutate(ReopenPullMutation(pullId))
    }

    suspend fun deleteBranch(refId: String) {
        github.mutate(DeleteBranchMutation(refId))
    }

    suspend fun restoreBranch(status: MergeStatus) {
        val repositoryId = status.head.repoId ?: throw GitHubException.NotFound("The repository of this branch no longer exists.")
        github.mutate(RestoreBranchMutation(repositoryId, "refs/heads/${status.head.name}", status.headSha))
    }

    /** Opens a pull request that undoes this one and returns its number. */
    suspend fun revert(pullId: String, title: String, body: String, draft: Boolean): Int =
        github.mutate(RevertPullMutation(pullId, title, body, draft)).revertPullRequest?.revertPullRequest?.number
            ?: throw GitHubException.Validation("GitHub could not revert this pull request.")

    private companion object {
        const val MAX_POLLS = 30
    }
}
