package io.github.kuucheen.bettergithub.feature.code.shared

import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.code.graphql.CommitOidQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.CreateBranchMutation

/** Creates the branch [name] at the commit [start] refers to, and returns the id of the new ref. */
suspend fun GitHubClient.createBranch(start: Location, name: String): String {
    val found = query(CommitOidQuery(start.repo.owner, start.repo.name, start.commitExpression)).repository
    val oid = found?.`object`?.oid ?: throw GitHubException.NotFound("There is no branch, tag or commit named ${start.ref}.")
    return createBranch(found.id, name, oid)
}

suspend fun GitHubClient.createBranch(repositoryId: String, name: String, oid: String): String =
    mutate(CreateBranchMutation(repositoryId, "refs/heads/$name", oid)).createRef?.ref?.id
        ?: throw GitHubException.Unexpected("GitHub didn't create the branch.")

/** Explains what is wrong with a branch [name], or returns null when Git accepts it. */
fun branchNameProblem(name: String): String? = when {
    name.isEmpty() -> "A branch name is required"
    name.any { it.isWhitespace() } -> "Branch names can't contain spaces"
    name.any { it in "~^:?*[\\" || it < ' ' } -> "Branch names can't contain ~ ^ : ? * [ or \\"
    ".." in name || "@{" in name || "//" in name -> "Branch names can't contain .. @{ or //"
    name.startsWith("-") || name.startsWith("/") || name.endsWith("/") || name.endsWith(".") -> "Branch names can't start or end like this"
    name.split('/').any { it.startsWith(".") || it.endsWith(".lock") } -> "Branch names can't contain parts like .name or name.lock"
    name == "@" || isSha(name) -> "This name is reserved"
    else -> null
}

/** Turns what somebody typed into a name Git accepts where that is obvious: spaces become dashes. */
fun suggestBranchName(text: String): String = text.trim().replace(Regex("\\s+"), "-")
