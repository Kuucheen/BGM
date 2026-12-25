package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.ui.graphics.vector.ImageVector
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.GitHubLinks
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoDetailsQuery
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOverviewQuery
import io.ktor.http.encodeURLPath

/**
 * A file shown as a tab below the file list, such as the README.
 *
 * It can come from another repository, because organizations keep shared guidelines in one called `.github`.
 * Only documents that [followsRef] exist in different versions on different branches.
 */
data class RepoDocument(
    val title: String,
    val icon: ImageVector,
    val repo: RepoId,
    val endpoint: String,
    val followsRef: Boolean = false,
)

/** A document rendered by GitHub. [folder] is where relative links in it start. */
data class RenderedDocument(val html: String, val path: String) {
    val folder: String get() = path.substringBeforeLast('/', "")
}

private val dataPath = Regex("data-path=\"([^\"]*)\"")

internal fun renderedDocument(html: String) = RenderedDocument(html, dataPath.find(html)?.groupValues?.get(1).orEmpty().replace("&amp;", "&").replace("&#39;", "'"))

internal fun readme(repo: RepoId) = RepoDocument("README", Octicons.Book16, repo, "/repos/$repo/readme", followsRef = true)

/** The tabs github.com shows, in its order. The ones after the README are known once [details] have arrived. */
internal fun documents(
    repo: RepoId,
    overview: RepoOverviewQuery.Repository,
    details: RepoDetailsQuery.Repository?,
): List<RepoDocument> = listOfNotNull(
    readme(repo),
    details?.codeOfConduct?.url?.let { linkedDocument("Code of conduct", Octicons.CodeOfConduct16, it) },
    details?.contributingGuidelines?.url?.let { linkedDocument("Contributing", Octicons.People16, it) },
    overview.licenseInfo?.let { RepoDocument(licenseTitle(it.name, it.spdxId), Octicons.Law16, repo, "/repos/$repo/license") },
    details?.securityPath()?.let { fileDocument("Security", Octicons.Shield16, repo, it) },
)

/** `MIT license`, or `License` when GitHub doesn't recognize the text. */
internal fun licenseTitle(name: String, spdxId: String?): String = when {
    spdxId != null && spdxId != "NOASSERTION" -> "$spdxId license"
    name.isBlank() || name == "Other" -> "License"
    else -> name
}

private fun linkedDocument(title: String, icon: ImageVector, url: String): RepoDocument? =
    (GitHubLinks.parse(url, host = url.substringAfter("://").substringBefore('/')) as? Route.File)?.let { fileDocument(title, icon, it.repo, it.path) }

private fun fileDocument(title: String, icon: ImageVector, repo: RepoId, path: String) =
    RepoDocument(title, icon, repo, "/repos/$repo/contents/${path.encodeURLPath()}")

private fun RepoDetailsQuery.Repository.securityPath(): String? = when {
    securityInGitHub != null -> ".github/SECURITY.md"
    securityInRoot != null -> "SECURITY.md"
    securityInDocs != null -> "docs/SECURITY.md"
    else -> null
}
