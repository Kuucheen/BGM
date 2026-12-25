package io.github.kuucheen.bettergithub.feature.insights.project

import io.github.kuucheen.bettergithub.feature.insights.graphql.CommunityQuery
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.Serializable

@Serializable
internal data class CommunityProfile(
    val healthPercentage: Int = 0, val files: Files = Files(), val contentReportsEnabled: Boolean? = null,
) {
    @Serializable
    data class Files(
        val readme: Link? = null, val license: Link? = null, val issueTemplate: Link? = null, val pullRequestTemplate: Link? = null,
    )

    @Serializable
    data class Link(val htmlUrl: String? = null)
}

/**
 * One line of the checklist. Tapping it opens [url] when it is done. Otherwise [suggestedFile] is what somebody would
 * have to add.
 */
internal data class CommunityStandard(
    val title: String,
    val isDone: Boolean,
    val detail: String? = null,
    val url: String? = null,
    val suggestedFile: String? = null,
)

internal data class Community(val percentage: Int, val standards: List<CommunityStandard>, val branch: String?)

internal fun communityOf(profile: CommunityProfile, repository: CommunityQuery.Repository): Community {
    val files = profile.files
    val issueTemplates = repository.issueTemplates.orEmpty().map { it.name }
    val standards = listOfNotNull(
        CommunityStandard("Description", !repository.description.isNullOrBlank(), repository.description),
        CommunityStandard("README", files.readme != null, url = files.readme?.htmlUrl, suggestedFile = "README.md"),
        CommunityStandard(
            "Code of conduct", repository.codeOfConduct != null, repository.codeOfConduct?.name?.takeIf { it != "Other" },
            repository.codeOfConduct?.url, "CODE_OF_CONDUCT.md",
        ),
        CommunityStandard(
            "Contributing", repository.contributingGuidelines != null,
            url = repository.contributingGuidelines?.url, suggestedFile = "CONTRIBUTING.md",
        ),
        CommunityStandard("License", repository.licenseInfo != null, repository.licenseInfo?.name, files.license?.htmlUrl, "LICENSE"),
        CommunityStandard(
            "Security policy",
            repository.isSecurityPolicyEnabled == true,
            url = repository.securityPolicyUrl,
            suggestedFile = "SECURITY.md",
        ),
        CommunityStandard(
            "Issue templates", files.issueTemplate != null || issueTemplates.isNotEmpty(), issueTemplates.joinToString().ifEmpty { null },
            files.issueTemplate?.htmlUrl, ".github/ISSUE_TEMPLATE/bug_report.md",
        ),
        CommunityStandard(
            "Pull request template", files.pullRequestTemplate != null || !repository.pullRequestTemplates.isNullOrEmpty(),
            url = files.pullRequestTemplate?.htmlUrl, suggestedFile = ".github/PULL_REQUEST_TEMPLATE.md",
        ),
        profile.contentReportsEnabled?.let { CommunityStandard("Repository admins accept content reports", it) },
    )
    return Community(profile.healthPercentage, standards, repository.defaultBranchRef?.name)
}

internal class CommunityModel(private val repo: RepoId, private val github: GitHubClient) : ScreenModel() {
    val community: Loader<Community> = loader {
        combine(
            github.cachedGet<CommunityProfile>("/repos/$repo/community/profile"),
            github.cachedQuery(CommunityQuery(repo.owner, repo.name)),
        ) { profile, data ->
            Cached(communityOf(profile.value, data.value.repository ?: throw GitHubException.NotFound()), profile.isFresh && data.isFresh)
        }
    }
}
