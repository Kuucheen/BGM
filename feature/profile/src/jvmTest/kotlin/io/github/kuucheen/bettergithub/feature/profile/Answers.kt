package io.github.kuucheen.bettergithub.feature.profile

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

private const val AVATAR = "https://avatars.githubusercontent.com/u/583231?v=4"
private const val PAGE = """"pageInfo":{"__typename":"PageInfo","hasNextPage":false,"endCursor":null}"""

private fun team(id: Int, name: String, description: String, children: Int = 0, privacy: String = "VISIBLE") =
    """{"__typename":"Team","id":"T$id","databaseId":$id,"slug":"${name.lowercase()}","name":"$name","description":"$description","privacy":"$privacy",
        "members":{"__typename":"TeamMemberConnection","totalCount":${id * 7}},"childTeams":{"__typename":"TeamConnection","totalCount":$children}"""

private fun member(login: String, name: String, role: String) =
    """{"__typename":"TeamMemberEdge","role":"$role","node":{"__typename":"User","id":"U_$login","databaseId":1,"login":"$login","name":"$name",
        "avatarUrl":"$AVATAR","bio":"Writes about Git","isViewer":${login == "octocat"},"viewerCanFollow":true,"viewerIsFollowing":false}}"""

private fun usage(product: String, sku: String, unit: String, quantity: Int, price: Double, net: Double = 0.0) =
    """{"product":"$product","sku":"$sku","unitType":"$unit","grossQuantity":$quantity,"grossAmount":${quantity * price},"netAmount":$net}"""

private fun count(name: String, type: String, total: Int) = """"$name":{"__typename":"$type","totalCount":$total}"""

/** A year without any contributions. */
private val emptyWeeks = (0 until 53 * 7).chunked(7).joinToString { week ->
    val days = week.joinToString {
        val date = LocalDate(2025, 12, 21).plus(it, DateTimeUnit.DAY)
        """{"__typename":"ContributionCalendarDay","date":"$date","contributionCount":0,"contributionLevel":"NONE"}"""
    }
    """{"__typename":"ContributionCalendarWeek","contributionDays":[$days]}"""
}

private const val VIEWER = """"__typename":"User","id":"U_1","login":"octocat","name":"The Octocat","avatarUrl":"$AVATAR","pronouns":"they/them",
    "bioHTML":"<div>I like fish and Git.</div>","company":"@github","location":"San Francisco","websiteUrl":"https://github.blog","isViewer":true,"isHireable":true,
    "isEmployee":true,"isGitHubStar":false,"isCampusExpert":false,"isBountyHunter":false,"isDeveloperProgramMember":true,"isFollowingViewer":false,
    "isSponsoringViewer":false,"viewerCanFollow":false,"viewerIsFollowing":false,"viewerIsSponsoring":false,"hasSponsorsListing":false,
    "status":{"__typename":"UserStatus","emoji":":dart:","emojiHTML":"<div><g-emoji>🎯</g-emoji></div>","message":"Focusing on the next release",
    "indicatesLimitedAvailability":true,"expiresAt":null,"organization":null},"itemShowcase":{"__typename":"ProfileItemShowcase","hasPinnedItems":false,
    "items":{"__typename":"PinnableItemConnection","nodes":[]}}"""

/** Answers for the octocat and an organization they own, by REST path or name of the GraphQL operation. */
internal val answers: Map<String, String> = mapOf(
    "ViewerProfile" to """{"data":{"viewer":{$VIEWER,"socialAccounts":{"__typename":"SocialAccountConnection","nodes":[]},
        "organizations":{"__typename":"OrganizationConnection","totalCount":1,"nodes":[{"__typename":"Organization","login":"octo-org","avatarUrl":"$AVATAR"}]},
        ${count("followers", "FollowerConnection", 25889)},${count("following", "FollowingConnection", 9)},
        ${count("repositories", "RepositoryConnection", 8)},${count("starredRepositories", "StarredRepositoryConnection", 3)},
        ${count("projectsV2", "ProjectV2Connection", 0)},${count("packages", "PackageConnection", 0)},${count("gists", "GistConnection", 8)},
        ${count("sponsors", "SponsorConnection", 0)},${count("sponsoring", "SponsorConnection", 0)}}}}""",
    "Contributions" to """{"data":{"user":{"__typename":"User","contributionsCollection":{"__typename":"ContributionsCollection","contributionYears":[2026,2025],
        "restrictedContributionsCount":0,"contributionCalendar":{"__typename":"ContributionCalendar","totalContributions":0,"weeks":[$emptyWeeks]}}}}}""",
    "StatusOrganizations" to """{"data":{"viewer":{"__typename":"User","organizations":{"__typename":"OrganizationConnection","nodes":[
        {"__typename":"Organization","id":"O_1","login":"octo-org"}]}}}}""",
    "OrganizationAccess" to """{"data":{"viewer":{"__typename":"User","login":"octocat"},"organization":{"__typename":"Organization",
        "viewerIsAMember":true,"viewerCanAdminister":true,"viewerCanCreateTeams":true}}}""",
    "Teams" to """{"data":{"organization":{"__typename":"Organization","teams":{"__typename":"TeamConnection","totalCount":3,$PAGE,"nodes":[
        ${team(1, "Docs", "Everybody who writes documentation, tutorials and release notes for the whole organization", 2)}},
        ${team(2, "Mobile", "")}},${team(3, "Security", "Reports go here first", privacy = "SECRET")}}]}}}}""",
    "TeamDetails" to """{"data":{"viewer":{"__typename":"User","login":"octocat"},"organization":{"__typename":"Organization","viewerCanAdminister":true,
        "team":${team(1, "Docs", "Everybody who writes documentation and release notes", 2)},"notificationSetting":"NOTIFICATIONS_ENABLED","viewerCanAdminister":true,
        "parentTeam":{"__typename":"Team","name":"Engineering","slug":"engineering"},"repositories":{"__typename":"TeamRepositoryConnection","totalCount":12},
        "reviewRequestDelegationEnabled":true,"reviewRequestDelegationAlgorithm":"LOAD_BALANCE","reviewRequestDelegationMemberCount":2,
        "reviewRequestDelegationNotifyTeam":false}}}}""",
    "TeamMembers" to """{"data":{"organization":{"__typename":"Organization","team":{"__typename":"Team","members":{"__typename":"TeamMemberConnection",
        "totalCount":2,$PAGE,"edges":[${member("octocat", "The Octocat", "MAINTAINER")},${member("hubot", "Hubot", "MEMBER")}]}}}}}""",
    "/orgs/octo-org" to """{"login":"octo-org","name":"Octo Organization","description":"Tools for fish","email":"hello@example.com","blog":"https://example.com",
        "location":"The sea","twitter_username":null,"billing_email":"money@example.com","two_factor_requirement_enabled":true,
        "default_repository_permission":"read","default_repository_branch":"main","members_can_create_public_repositories":false,
        "members_can_create_private_repositories":true,"members_can_fork_private_repositories":false,"members_can_create_public_pages":true,
        "members_can_create_private_pages":true,"members_can_delete_repositories":true,"members_can_change_repo_visibility":false,"members_can_create_teams":true,
        "web_commit_signoff_required":true,"has_organization_projects":true,"has_repository_projects":true,"deploy_keys_enabled_for_repositories":false}""",
    "/orgs/octo-org/actions/permissions" to """{"enabled_repositories":"all","allowed_actions":"selected","sha_pinning_required":true}""",
    "/orgs/octo-org/actions/permissions/workflow" to """{"default_workflow_permissions":"read","can_approve_pull_request_reviews":false}""",
    "/orgs/octo-org/actions/secrets" to """{"total_count":2,"secrets":[
        {"name":"MAVEN_CENTRAL_PASSWORD","visibility":"selected","created_at":"2025-01-01T00:00:00Z","updated_at":"2026-11-01T00:00:00Z"},
        {"name":"NPM_TOKEN","visibility":"all","created_at":"2025-01-01T00:00:00Z","updated_at":"2025-06-01T00:00:00Z"}]}""",
    "/orgs/octo-org/hooks" to """[{"id":1,"active":true,"events":["push","issues","release","star"],"config":{"url":"https://ci.example.com/hooks/github/organization"}},
        {"id":2,"active":false,"events":["*"],"config":{"url":"https://chat.example.com/github"}}]""",
    "/orgs/octo-org/installations" to """{"total_count":2,"installations":[
        {"id":1,"app_slug":"renovate","html_url":"https://github.com","repository_selection":"all","permissions":{"contents":"write","issues":"write"},
        "created_at":"2024-01-01T00:00:00Z","suspended_at":null},{"id":2,"app_slug":"an-app-with-a-very-long-name-that-does-not-fit","html_url":"https://github.com",
        "repository_selection":"selected","permissions":{"metadata":"read"},"created_at":"2023-01-01T00:00:00Z","suspended_at":"2026-01-01T00:00:00Z"}]}""",
    "/orgs/octo-org/code-security/configurations" to """[{"id":17,"name":"GitHub recommended","description":"Suggested settings for Dependabot, secret scanning, and code scanning.",
        "target_type":"global","enforcement":"enforced","dependency_graph":"enabled","dependabot_alerts":"enabled","code_scanning_default_setup":"enabled",
        "secret_scanning":"enabled","secret_scanning_push_protection":"enabled"},{"id":18,"name":"Minimal","description":"","target_type":"organization"}]""",
    "/orgs/octo-org/code-security/configurations/defaults" to """[{"default_for_new_repos":"public","configuration":{"id":17,"name":"GitHub recommended"}}]""",
    "/orgs/octo-org/copilot/billing" to """{"seat_breakdown":{"total":3,"active_this_cycle":2,"inactive_this_cycle":1,"pending_cancellation":1},
        "plan_type":"business","seat_management_setting":"assign_selected","public_code_suggestions":"block","ide_chat":"enabled","platform_chat":"unconfigured"}""",
    "/orgs/octo-org/copilot/billing/seats" to """{"total_seats":3,"seats":[
        {"assignee":{"login":"octocat","avatar_url":"$AVATAR"},"created_at":"2025-01-01T00:00:00Z","last_activity_at":"2026-12-20T00:00:00Z","last_activity_editor":"vscode/1.99.3"},
        {"assignee":{"login":"hubot","avatar_url":"$AVATAR"},"created_at":"2025-01-01T00:00:00Z"},
        {"assignee":{"login":"mona","avatar_url":"$AVATAR"},"created_at":"2025-01-01T00:00:00Z","pending_cancellation_date":"2026-12-31"}]}""",
    "/organizations/octo-org/settings/billing/usage/summary" to """{"usageItems":[${usage("actions", "actions_linux", "Minutes", 15230, 0.006, 21.4)},
        ${usage("actions", "actions_macos", "Minutes", 310, 0.062)},${usage("actions", "actions_storage", "GigabyteHours", 5400, 0.0003)},
        ${usage("copilot", "copilot_for_business", "UserMonths", 3, 19.0, 57.0)}]}""",
    "/orgs/octo-org/audit-log" to """[{"@timestamp":1798100000000,"_document_id":"a","action":"repo.create","actor":"octocat","repo":"octo-org/fish"},
        {"@timestamp":1797900000000,"_document_id":"b","action":"org.add_member","actor":"octocat","user":"hubot"}]""",
)
