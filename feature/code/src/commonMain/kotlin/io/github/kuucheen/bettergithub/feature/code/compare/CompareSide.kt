package io.github.kuucheen.bettergithub.feature.code.compare

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.code.DiffFileResponse
import io.github.kuucheen.bettergithub.core.data.Account
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.Commit
import io.github.kuucheen.bettergithub.feature.code.history.CommitSummary
import io.github.kuucheen.bettergithub.feature.code.history.Person
import io.github.kuucheen.bettergithub.feature.code.history.toSummary
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/** One end of a comparison: a branch, tag or commit, possibly of a fork. */
@Immutable
data class CompareSide(val repo: RepoId, val ref: String) {
    /** How GitHub names this end in a comparison that belongs to [home]. */
    fun nameIn(home: RepoId): String = when {
        repo == home -> ref
        repo.name == home.name -> "${repo.owner}:$ref"
        else -> "${repo.owner}:${repo.name}:$ref"
    }

    companion object {
        /** Reads `main`, `octocat:main` and `octocat:hello-world:main`. */
        fun parse(text: String, home: RepoId): CompareSide {
            val parts = text.split(':')
            return when (parts.size) {
                1 -> CompareSide(home, text)
                2 -> CompareSide(RepoId(parts[0], home.name), parts[1])
                else -> CompareSide(RepoId(parts[0], parts[1]), parts.drop(2).joinToString(":"))
            }
        }
    }
}

@Serializable
data class CompareResponse(
    val status: String,
    val aheadBy: Int = 0,
    val behindBy: Int = 0,
    val totalCommits: Int = 0,
    val files: List<DiffFileResponse> = emptyList(),
)

@Serializable
data class CommitResponse(val sha: String, val commit: Commit, val author: Account? = null) {
    @Serializable
    data class Commit(
        val message: String,
        val committer: Signer? = null,
        val author: Signer? = null,
        val verification: Verification? = null,
        val commentCount: Int = 0,
    )

    @Serializable
    data class Signer(val name: String? = null, val date: Instant? = null)

    @Serializable
    data class Verification(val verified: Boolean = false)

    @Serializable
    data class Account(val login: String? = null, val avatarUrl: String? = null)

    fun toSummary() = CommitSummary(
        sha = sha,
        headline = commit.message.substringBefore('\n'),
        body = commit.message.substringAfter('\n', "").trim(),
        date = commit.committer?.date ?: commit.author?.date ?: Instant.DISTANT_PAST,
        authors = listOf(Person(commit.author?.name.orEmpty(), author?.login, author?.avatarUrl)),
        isVerified = commit.verification?.verified == true,
        commentCount = commit.commentCount,
    )
}

@Serializable
data class RepositoryResponse(
    val fullName: String,
    val parent: RepositoryResponse? = null,
    val source: RepositoryResponse? = null,
    val defaultBranch: String? = null,
)
