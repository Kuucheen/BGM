package io.github.kuucheen.bettergithub.feature.reposettings.pages

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.optional
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

@Serializable
data class PagesSource(val branch: String, val path: String = "/") {
    fun toBody(): JsonObject = jsonBody("branch" to branch, "path" to path)
}

@Serializable
data class PagesCertificate(val state: String, val description: String = "", val expiresAt: String? = null)

@Serializable
data class PagesSite(
    val status: String? = null,
    val cname: String? = null,
    val protectedDomainState: String? = null,
    val htmlUrl: String? = null,
    val buildType: String? = null,
    val source: PagesSource? = null,
    val public: Boolean = true,
    val httpsCertificate: PagesCertificate? = null,
    val httpsEnforced: Boolean = false,
) {
    val usesWorkflow: Boolean get() = buildType == WORKFLOW

    companion object {
        const val WORKFLOW = "workflow"
        const val LEGACY = "legacy"
    }
}

@Serializable
data class BuildError(val message: String? = null)

@Serializable
data class Pusher(val login: String)

@Serializable
data class PagesBuild(
    val status: String, val error: BuildError = BuildError(), val pusher: Pusher? = null, val commit: String = "", val createdAt: Instant,
)

/** [site] is null while the repository has none. */
data class PagesState(val site: PagesSite?, val builds: List<PagesBuild> = emptyList())

class PagesModel(repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/pages"

    val pages: Loader<PagesState> = freshLoader {
        val site = try {
            github.get<PagesSite>(path)
        } catch (_: GitHubException.NotFound) {
            null
        }
        val builds = if (site == null || site.usesWorkflow) null else optional { github.getPage<PagesBuild>(
            "$path/builds", null, perPage = 10,
        ).items }
        PagesState(site, builds.orEmpty())
    }

    fun create(source: PagesSource?) {
        action(CREATE) {
            val type = if (source == null) PagesSite.WORKFLOW else PagesSite.LEGACY
            github.post<Unit>(path, jsonBody("build_type" to type, "source" to source?.toBody()))
            pages.reload()
        }
    }

    fun setSource(site: PagesSite, source: PagesSource) =
        change(
            "source", site, site.copy(source = source, buildType = PagesSite.LEGACY),
            jsonBody("build_type" to PagesSite.LEGACY, "source" to source.toBody()),
        )

    fun useWorkflow(site: PagesSite) = change(
        "source", site, site.copy(buildType = PagesSite.WORKFLOW), jsonBody("build_type" to PagesSite.WORKFLOW),
    )

    /** GitHub removes the domain when it is sent null, and keeps it when it is not mentioned. */
    fun setDomain(site: PagesSite, domain: String?) = change(
        "cname", site, site.copy(cname = domain), jsonBody("cname" to (domain ?: JsonNull)),
    )

    fun setHttps(site: PagesSite, enforced: Boolean) =
        change("https", site, site.copy(httpsEnforced = enforced), jsonBody("https_enforced" to enforced))

    fun rebuild() {
        action(REBUILD) {
            github.post<Unit>("$path/builds")
            delay(1_000)
            pages.reload()
        }
    }

    fun unpublish() {
        action(UNPUBLISH) {
            github.delete(path)
            pages.update { PagesState(site = null) }
        }
    }

    private fun change(key: String, old: PagesSite, new: PagesSite, body: JsonObject) =
        pages.change(key, old, new, { copy(site = it) }) { github.put<Unit>(path, body) }

    companion object {
        const val CREATE = "create"
        const val REBUILD = "rebuild"
        const val UNPUBLISH = "unpublish"
    }
}
