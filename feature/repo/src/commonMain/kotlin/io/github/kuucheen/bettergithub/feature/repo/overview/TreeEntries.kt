package io.github.kuucheen.bettergithub.feature.repo.overview

import io.github.kuucheen.bettergithub.core.navigation.GitHubLinks
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.feature.repo.graphql.RootFolderQuery

internal enum class EntryKind { Folder, Submodule, Symlink, File }

/** Git's file mode of symbolic links. */
private const val SYMLINK_MODE = 0xA000

internal val RootFolderQuery.Entry.kind: EntryKind
    get() = when {
        type == "tree" -> EntryKind.Folder
        type == "commit" -> EntryKind.Submodule
        mode == SYMLINK_MODE -> EntryKind.Symlink
        else -> EntryKind.File
    }

/** Folders and submodules come before files. */
internal val RootFolderQuery.Entry.isFolder: Boolean get() = type != "blob"

internal fun Navigator.open(repo: RepoId, ref: RepoRef?, entry: RootFolderQuery.Entry) {
    val path = entry.path ?: entry.name
    when (entry.kind) {
        EntryKind.Folder -> navigate(Route.Tree(repo, ref?.name, path))
        EntryKind.Submodule -> {
            val web = webUrl(Route.Repo(repo)).orEmpty().removeSuffix("/$repo")
            val address = submoduleAddress(repo, entry.submodule?.gitUrl ?: return, web)
            val target = GitHubLinks.parse(address, web.substringAfter("://"))
            val commit = entry.submodule.subprojectCommitOid
            if (target is Route.Repo && commit != null) navigate(Route.Tree(target.repo, commit)) else openUrl(address)
        }
        EntryKind.Symlink, EntryKind.File -> navigate(Route.File(repo, ref?.name, path))
    }
}

/** Turns what is written in `.gitmodules` into a web address: SSH addresses, and paths relative to [repo], which is on [web]. */
internal fun submoduleAddress(repo: RepoId, gitUrl: String, web: String): String {
    val url = gitUrl.removeSuffix(".git")
    return when {
        url.startsWith("../../") -> "$web/${url.removePrefix("../../")}"
        url.startsWith("../") -> "$web/${repo.owner}/${url.removePrefix("../")}"
        url.startsWith("ssh://") -> "https://" + url.removePrefix("ssh://").substringAfter('@')
        "://" in url -> url.replaceBefore("://", "https")
        '@' in url -> "https://" + url.substringAfter('@').replaceFirst(':', '/')
        else -> url
    }
}
