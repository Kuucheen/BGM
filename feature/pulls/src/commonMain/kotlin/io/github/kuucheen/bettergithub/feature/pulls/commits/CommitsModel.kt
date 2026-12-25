package io.github.kuucheen.bettergithub.feature.pulls.commits

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.conversation.CommitUi
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.pulls.graphql.PullCommitsQuery

/** A commit of a pull request with the rest of its message below the first line. */
@Immutable
data class PullCommit(val commit: CommitUi, val description: String)

class CommitsModel(private val repo: RepoId, private val number: Int, private val github: GitHubClient) : ScreenModel() {
    val commits: Pager<PullCommit> = pager({ it.commit.oid }) { cursor ->
        val page = github.query(PullCommitsQuery(repo.owner, repo.name, number, cursor)).repository?.pullRequest?.commits
            ?: throw GitHubException.NotFound()
        Page(
            page.nodes.orEmpty().mapNotNull { it?.commit }.map { PullCommit(it.commitReference.toUi(), it.messageBody.trim()) },
            page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage },
            page.totalCount,
        )
    }
}
