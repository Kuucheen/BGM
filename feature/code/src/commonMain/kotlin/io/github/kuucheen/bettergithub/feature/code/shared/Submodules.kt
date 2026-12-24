package io.github.kuucheen.bettergithub.feature.code.shared

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route

/** Where a submodule leads: to the pinned commit when it is a repository on the same host, otherwise to its address. */
sealed interface SubmoduleTarget {
    data class InApp(val route: Route) : SubmoduleTarget

    data class Web(val url: String) : SubmoduleTarget
}

/**
 * Understands the addresses found in `.gitmodules`: `https://…`, `git@host:owner/name.git`, `ssh://…`, and paths
 * relative to [repo] such as `../name.git`. Returns null for anything else.
 */
fun submoduleTarget(gitUrl: String, commit: String?, repo: RepoId, host: String): SubmoduleTarget? {
    val url = gitUrl.trim().removeSuffix("/").removeSuffix(".git")
    if (url.startsWith("../")) {
        val name = url.substringAfterLast('/')
        val owner = if (url.startsWith("../../")) url.split('/').dropLast(1).last().takeIf { it != ".." } else repo.owner
        return owner?.let { SubmoduleTarget.InApp(Route.Tree(RepoId(it, name), commit)) }
    }
    val address = when {
        "://" in url -> url.substringAfter("://").substringAfter('@')
        '@' in url && ':' in url -> url.substringAfter('@').replaceFirst(':', '/')
        else -> return null
    }
    val parts = address.split('/')
    return if (parts.size == 3 && parts[0].equals(host, ignoreCase = true)) {
        SubmoduleTarget.InApp(Route.Tree(RepoId(parts[1], parts[2]), commit))
    } else {
        SubmoduleTarget.Web("https://$address")
    }
}
