package io.github.kuucheen.bettergithub.feature.reposettings.rules

import io.github.kuucheen.bettergithub.core.network.jsonBody
import kotlinx.serialization.json.JsonObject

private val refs = setOf(RulesetTarget.Branch, RulesetTarget.Tag)
private val branches = setOf(RulesetTarget.Branch)
private val pushes = setOf(RulesetTarget.Push)

/**
 * The rules that can be changed here, in the order of github.com. [defaults] are the options of a rule that was just turned on.
 * [listParameter] is the name of the list of texts that some rules consist of.
 */
enum class RuleType(
    val api: String,
    val title: String,
    val description: String,
    val targets: Set<RulesetTarget>,
    val defaults: JsonObject? = null,
    val listParameter: String? = null,
) {
    Creation("creation", "Restrict creations", "Only allow users with bypass permission to create matching refs.", refs),
    Update(
        "update", "Restrict updates", "Only allow users with bypass permission to update matching refs.", refs,
        jsonBody("update_allows_fetch_and_merge" to false),
    ),
    Deletion("deletion", "Restrict deletions", "Only allow users with bypass permissions to delete matching refs.", refs),
    LinearHistory("required_linear_history", "Require linear history", "Prevent merge commits from being pushed to matching refs.", refs),
    MergeQueue(
        "merge_queue", "Require merge queue", "Merges must be performed via a merge queue.", branches,
        jsonBody(
            "merge_method" to "MERGE", "grouping_strategy" to "ALLGREEN", "max_entries_to_build" to 5, "min_entries_to_merge" to 1,
            "max_entries_to_merge" to 5, "min_entries_to_merge_wait_minutes" to 5, "check_response_timeout_minutes" to 60,
        ),
    ),
    Deployments(
        "required_deployments", "Require deployments to succeed",
        "Choose which environments must be successfully deployed to before refs can be pushed into a ref that matches this rule.",
        refs, jsonBody("required_deployment_environments" to emptyList<String>()),
    ),
    Signatures("required_signatures", "Require signed commits", "Commits pushed to matching refs must have verified signatures.", refs),
    PullRequest(
        "pull_request", "Require a pull request before merging",
        "Require all commits be made to a non-target branch and submitted via a pull request before they can be merged.", branches,
        jsonBody(
            "required_approving_review_count" to 0, "dismiss_stale_reviews_on_push" to false, "require_code_owner_review" to false,
            "require_last_push_approval" to false, "required_review_thread_resolution" to false,
            "allowed_merge_methods" to listOf("merge", "squash", "rebase"),
        ),
    ),
    StatusChecks(
        "required_status_checks", "Require status checks to pass",
        "Choose which status checks must pass before the ref is updated. When enabled, commits must first be pushed to another ref " +
            "where the checks pass.",
        refs,
        jsonBody(
            "required_status_checks" to emptyList<String>(), "strict_required_status_checks_policy" to false,
            "do_not_enforce_on_create" to false,
        ),
    ),
    ForcePush("non_fast_forward", "Block force pushes", "Prevent users with push access from force pushing to refs.", refs),
    CodeScanning(
        "code_scanning", "Require code scanning results", "CodeQL must have results without severe alerts before the ref is updated.",
        branches,
        jsonBody(
            "code_scanning_tools" to listOf(
                jsonBody("tool" to "CodeQL", "security_alerts_threshold" to "high_or_higher", "alerts_threshold" to "errors"),
            ),
        ),
    ),
    CopilotReview(
        "copilot_code_review", "Automatically request Copilot code review",
        "Request Copilot code review for new pull requests automatically if the author has access to it.", branches,
        jsonBody("review_on_push" to false, "review_draft_pull_requests" to false),
    ),
    FilePaths(
        "file_path_restriction", "Restrict file paths", "Prevent commits that include changes in specified file paths from being pushed.",
        pushes,
        jsonBody("restricted_file_paths" to emptyList<String>()), "restricted_file_paths",
    ),
    PathLength(
        "max_file_path_length", "Restrict file path length", "Prevent commits that include file paths that exceed a character limit.",
        pushes,
        jsonBody("max_file_path_length" to 256),
    ),
    FileExtensions(
        "file_extension_restriction", "Restrict file extensions", "Prevent commits that include files with specified file extensions.",
        pushes,
        jsonBody("restricted_file_extensions" to emptyList<String>()), "restricted_file_extensions",
    ),
    FileSize(
        "max_file_size", "Restrict file size", "Prevent commits with files that exceed a size limit in megabytes.", pushes,
        jsonBody("max_file_size" to 10),
    ),
    ;

    companion object {
        fun of(api: String): RuleType? = entries.firstOrNull { it.api == api }

        /** A readable name for any rule, also those that can't be changed here. */
        fun title(api: String): String = of(api)?.title ?: api.replace('_', ' ').replaceFirstChar(Char::uppercase)
    }
}
