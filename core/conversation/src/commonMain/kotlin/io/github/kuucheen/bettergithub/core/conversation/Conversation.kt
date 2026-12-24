package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.navigation.RepoId

/** What all comments on a screen have in common. */
@Immutable
data class Conversation(
    val repo: RepoId,
    /** Carries out reactions, edits and so on. Null shows the comments without any actions. */
    val comments: CommentController? = null,
    /** Login of the person who opened the issue, pull request or discussion. Their comments get the label "Author". */
    val subjectAuthor: String? = null,
    /** Logins suggested first after typing `@`. */
    val mentions: List<String> = emptyList(),
    /** Usually `composer::quote`. Null hides "Quote reply". */
    val onQuote: ((CommentUi) -> Unit)? = null,
)
