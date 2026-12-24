package io.github.kuucheen.bettergithub.feature.code.history

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.graphql.type.StatusState
import io.github.kuucheen.bettergithub.core.ui.CheckState
import io.github.kuucheen.bettergithub.feature.code.graphql.fragment.CommitPerson
import io.github.kuucheen.bettergithub.feature.code.graphql.fragment.CommitRow
import kotlin.time.Instant

/** Somebody named in a commit. [login] is null when GitHub knows no account with that email address, and for apps. */
@Immutable
data class Person(val name: String, val login: String?, val avatarUrl: String?) {
    val displayName: String get() = login ?: name
}

@Immutable
data class CommitSummary(
    val sha: String,
    val headline: String,
    val body: String,
    val date: Instant,
    /** The author, followed by the co-authors from the message. */
    val authors: List<Person>,
    val isVerified: Boolean = false,
    val checks: CheckState? = null,
    val checkCount: Int = 0,
    val commentCount: Int = 0,
) {
    val shortSha: String get() = sha.take(7)
    val message: String get() = if (body.isEmpty()) headline else "$headline\n\n$body"
}

fun CommitPerson.toPerson() = Person(name.orEmpty().ifEmpty { email.orEmpty() }, user?.login, avatarUrl)

fun CommitRow.toSummary() = CommitSummary(
    sha = oid,
    headline = messageHeadline,
    body = messageBody,
    date = committedDate,
    authors = authors.nodes.orEmpty().mapNotNull { it?.commitPerson?.toPerson() },
    isVerified = signature?.isValid == true,
    checks = statusCheckRollup?.state?.toCheckState(),
    checkCount = statusCheckRollup?.contexts?.totalCount ?: 0,
    commentCount = comments.totalCount,
)

fun StatusState.toCheckState(): CheckState? = when (this) {
    StatusState.SUCCESS -> CheckState.Success
    StatusState.FAILURE, StatusState.ERROR -> CheckState.Failure
    StatusState.PENDING, StatusState.EXPECTED -> CheckState.Pending
    StatusState.UNKNOWN__ -> null
}

/** `octocat`, `octocat and hubot`, or `octocat and 3 others`. */
fun List<Person>.names(): String = when (size) {
    0 -> "Unknown"
    1 -> first().displayName
    2 -> "${first().displayName} and ${last().displayName}"
    else -> "${first().displayName} and ${size - 1} others"
}
