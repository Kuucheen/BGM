package io.github.kuucheen.bettergithub.feature.code.commit

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.graphql.type.ComparisonStatus
import io.github.kuucheen.bettergithub.core.network.graphql.type.GitSignatureState
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestState
import io.github.kuucheen.bettergithub.feature.code.graphql.CommitDetailQuery
import io.github.kuucheen.bettergithub.feature.code.history.CommitSummary
import io.github.kuucheen.bettergithub.feature.code.history.Person
import io.github.kuucheen.bettergithub.feature.code.history.toPerson
import io.github.kuucheen.bettergithub.feature.code.history.toSummary
import kotlin.time.Instant

@Immutable
data class Signature(
    val state: GitSignatureState,
    val byGitHub: Boolean,
    val signer: String?,
    val keyId: String?,
    val verifiedAt: Instant?,
) {
    val isValid: Boolean get() = state == GitSignatureState.VALID
}

@Immutable
data class LinkedPull(val repo: RepoId, val number: Int, val title: String, val state: SubjectState)

@Immutable
data class CommitDetail(
    val summary: CommitSummary,
    val bodyHtml: String,
    val committer: Person?,
    val authoredDate: Instant,
    val authoredByCommitter: Boolean,
    val additions: Int,
    val deletions: Int,
    val changedFiles: Int?,
    val signature: Signature?,
    val parents: List<String>,
    /** The default branch, if it contains the commit. */
    val includedIn: String?,
    val pulls: List<LinkedPull>,
)

fun CommitDetailQuery.Data.toDetail(): CommitDetail {
    val repository = repository ?: throw GitHubException.NotFound()
    val commit = repository.`object`?.onCommit ?: throw GitHubException.NotFound("This commit doesn't exist in this repository.")
    val branch = repository.defaultBranchRef
    return CommitDetail(
        summary = commit.commitRow.toSummary(),
        bodyHtml = commit.messageBodyHTML,
        committer = commit.committer?.commitPerson?.toPerson(),
        authoredDate = commit.authoredDate,
        // Changes made on the website are committed by GitHub itself, which nobody needs to know.
        authoredByCommitter = commit.authoredByCommitter || commit.committedViaWeb,
        additions = commit.additions,
        deletions = commit.deletions,
        changedFiles = commit.changedFilesIfAvailable,
        signature = commit.signature?.let {
            Signature(
                it.state,
                it.wasSignedByGitHub,
                it.signer?.login,
                it.onGpgSignature?.keyId ?: it.onSshSignature?.keyFingerprint,
                it.verifiedAt,
            )
        },
        parents = commit.parents.nodes.orEmpty().mapNotNull { it?.oid },
        includedIn = branch?.name?.takeIf { branch.compare?.status in setOf(ComparisonStatus.BEHIND, ComparisonStatus.IDENTICAL) },
        pulls = commit.associatedPullRequests?.nodes.orEmpty().mapNotNull { pull ->
            val repo = pull?.repository?.nameWithOwner?.let(RepoId::parse)
            if (repo == null) null else LinkedPull(repo, pull.number, pull.title, pullState(pull.state, pull.isDraft))
        },
    )
}

fun pullState(state: PullRequestState, isDraft: Boolean, isQueued: Boolean = false): SubjectState = when {
    state == PullRequestState.MERGED -> SubjectState.PullMerged
    state == PullRequestState.CLOSED -> SubjectState.PullClosed
    isQueued -> SubjectState.PullQueued
    isDraft -> SubjectState.PullDraft
    else -> SubjectState.PullOpen
}

/** Why GitHub trusts a signature or doesn't, in the words of github.com. */
fun Signature.explanation(): String = when (state) {
    GitSignatureState.VALID ->
        if (byGitHub) {
            "This commit was created on GitHub.com and signed with GitHub's verified signature."
        } else {
            "This commit was signed with the committer's verified signature."
        }
    GitSignatureState.UNVERIFIED_EMAIL -> "The email in this signature isn't verified."
    GitSignatureState.NO_USER -> "No user is associated with the committer email."
    GitSignatureState.UNKNOWN_KEY -> "The key that signed this commit isn't known to GitHub."
    GitSignatureState.BAD_EMAIL -> "The email in this signature doesn't match the committer email."
    GitSignatureState.EXPIRED_KEY -> "The key that signed this commit has expired."
    GitSignatureState.NOT_SIGNING_KEY -> "The key that signed this commit isn't meant for signing."
    GitSignatureState.OCSP_REVOKED -> "The certificate that signed this commit was revoked."
    else -> "The signature of this commit could not be verified."
}
