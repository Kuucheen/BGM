package io.github.kuucheen.bettergithub.feature.notifications

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One entry of the inbox as `GET /notifications` describes it. */
@Serializable
data class NotificationThread(
    val id: String,
    @SerialName("reason") val reasonName: String,
    val unread: Boolean,
    val updatedAt: Instant,
    val subject: Subject,
    val repository: Repository,
) {
    @Serializable
    data class Subject(
        val title: String,
        @SerialName("type") val typeName: String,
        /** Address in the REST API. Missing for check suites, invitations and alerts. */
        val url: String? = null,
        val latestCommentUrl: String? = null,
    )

    @Serializable
    data class Repository(val fullName: String, val private: Boolean = false, val owner: Owner)

    @Serializable
    data class Owner(val login: String, val avatarUrl: String)

    val repo: RepoId get() = RepoId(repository.owner.login, repository.fullName.substringAfter('/'))
    val reason: Reason get() = Reason.of(reasonName)
    val type: SubjectType get() = SubjectType.of(subject.typeName)

    /** The number of an issue, pull request or discussion. */
    val number: Int? get() = if (type.isNumbered) subject.url?.substringAfterLast('/')?.toIntOrNull() else null
}

/** What a notification is about. [queryNames] are the values of `is:` in filters. */
enum class SubjectType(val apiName: String, val title: String, vararg val queryNames: String) {
    Issue("Issue", "Issues", "issue", "issue-or-pull-request"),
    PullRequest("PullRequest", "Pull requests", "pr", "pull-request", "issue-or-pull-request"),
    Discussion("Discussion", "Discussions", "discussion"),
    Release("Release", "Releases", "release"),
    CheckSuite("CheckSuite", "Workflow runs", "check-suite"),
    WorkflowRun("WorkflowRun", "Deployment reviews", "workflow-run"),
    Commit("Commit", "Commits", "commit"),
    Invitation("RepositoryInvitation", "Invitations", "repository-invitation"),
    VulnerabilityAlert("RepositoryVulnerabilityAlert", "Vulnerability alerts", "repository-vulnerability-alert"),
    DependabotAlerts("RepositoryDependabotAlertsThread", "Dependabot alerts", "repository-dependabot-alerts-thread"),
    Advisory("RepositoryAdvisory", "Security advisories", "repository-advisory"),
    Other("", "Other"),
    ;

    val isNumbered get() = this == Issue || this == PullRequest || this == Discussion

    companion object {
        val allQueryNames: Set<String> = entries.flatMapTo(HashSet()) { it.queryNames.toList() }

        fun of(apiName: String) = entries.firstOrNull { it.apiName == apiName } ?: Other
    }
}

/** Why the user got a notification. [queryName] is the value of `reason:` in filters, as on github.com. */
enum class Reason(val apiName: String, val queryName: String, val title: String, val category: ReasonCategory) {
    Mention("mention", "mention", "Mentioned", ReasonCategory.Mentions),
    TeamMention("team_mention", "team-mention", "Team mentioned", ReasonCategory.Mentions),
    ReviewRequested("review_requested", "review-requested", "Review requested", ReasonCategory.Reviews),
    ApprovalRequested("approval_requested", "approval-requested", "Approval requested", ReasonCategory.Reviews),
    Assign("assign", "assign", "Assigned", ReasonCategory.Assignments),
    Author("author", "author", "Author", ReasonCategory.Conversations),
    Comment("comment", "comment", "Commented", ReasonCategory.Conversations),
    StateChange("state_change", "state-change", "State change", ReasonCategory.Conversations),
    Manual("manual", "manual", "Subscribed manually", ReasonCategory.Conversations),
    YourActivity("your_activity", "your-activity", "Your activity", ReasonCategory.Conversations),
    CiActivity("ci_activity", "ci-activity", "CI activity", ReasonCategory.Actions),
    SecurityAlert("security_alert", "security-alert", "Security alert", ReasonCategory.Security),
    SecurityAdvisoryCredit("security_advisory_credit", "security-advisory-credit", "Advisory credit", ReasonCategory.Security),
    Invitation("invitation", "invitation", "Invitation", ReasonCategory.Invitations),
    FeatureRequested("member_feature_requested", "member-feature-requested", "Feature requested", ReasonCategory.Invitations),
    Subscribed("subscribed", "subscribed", "Watching", ReasonCategory.Watching),
    ;

    /** The user takes part in the conversation, instead of only watching the repository. */
    val isParticipating get() = this != Subscribed && this != CiActivity && this != SecurityAlert

    companion object {
        fun of(apiName: String) = entries.firstOrNull { it.apiName == apiName } ?: Subscribed
    }
}

/** Kinds of notifications people treat differently. Each is a notification channel on Android. */
enum class ReasonCategory(val title: String, val description: String) {
    Mentions("Mentions", "You or one of your teams was @mentioned"),
    Reviews("Review requests", "Somebody is waiting for your review or approval"),
    Assignments("Assignments", "Issues and pull requests assigned to you"),
    Conversations("Conversations", "News in issues, pull requests and discussions you take part in"),
    Actions("Actions", "Results of workflow runs you started"),
    Security("Security", "Vulnerabilities in your repositories"),
    Invitations("Invitations and requests", "Invitations to repositories and requests of your organization"),
    Watching("Watched repositories", "Everything else in repositories you watch"),
}
