package io.github.kuucheen.bettergithub.feature.pulls.create

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.feature.pulls.merge.headline

@Immutable
data class PullText(val title: String, val body: String)

/** The message of a commit, divided like Git does. */
@Immutable
data class CommitMessage(val headline: String, val body: String) {
    companion object {
        fun of(message: String) = CommitMessage(message.substringBefore('\n').trim(), message.substringAfter('\n', "").trim())
    }
}

/**
 * What github.com suggests for a new pull request: the message of its [onlyCommit], or else the name of the [branch] as a
 * sentence. The [template] of the repository always follows.
 */
fun suggestPullText(onlyCommit: CommitMessage?, branch: String, template: String?): PullText = PullText(
    title = onlyCommit?.headline ?: branch.replace('-', ' ').replace('_', ' ').trim().replaceFirstChar(Char::uppercase),
    body = listOfNotNull(onlyCommit?.body, template?.trim()).filter { it.isNotEmpty() }.joinToString("\n\n"),
)
