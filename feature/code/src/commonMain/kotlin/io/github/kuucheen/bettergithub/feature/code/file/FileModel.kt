package io.github.kuucheen.bettergithub.feature.code.file

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.FileActions
import io.github.kuucheen.bettergithub.core.data.RecentStore
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.code.branches.of
import io.github.kuucheen.bettergithub.feature.code.find.addFile
import io.github.kuucheen.bettergithub.feature.code.graphql.FileContentQuery
import io.github.kuucheen.bettergithub.feature.code.graphql.FileContributorsQuery
import io.github.kuucheen.bettergithub.feature.code.history.Person
import io.github.kuucheen.bettergithub.feature.code.history.toPerson
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.RefResolver
import io.github.kuucheen.bettergithub.feature.code.shared.RepoChanges
import io.github.kuucheen.bettergithub.feature.code.shared.contentsPath
import io.github.kuucheen.bettergithub.feature.code.shared.settled
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/** Like `ACCEPT_RAW`, but doesn't claim that images are JSON, which the GitHub CLI behind the proxy for tests believes. */
private const val ACCEPT_BYTES = "application/vnd.github.raw"

/** Somebody who changed a file, and in how many of its latest commits. */
data class Contributor(val person: Person, val commits: Int)

class FileModel(
    start: Location,
    private val github: GitHubClient,
    private val resolver: RefResolver,
    private val files: FileActions,
    private val recents: RecentStore,
    changes: RepoChanges,
) : ScreenModel() {
    private val repo = start.repo

    val file: Loader<FileContent> = loader { resolver.locate(start, ::load) }

    /** The file as HTML, for formats GitHub renders. */
    val html: Loader<String> = freshLoader {
        val file = loadedFile()
        github.getText(file.location.contentsPath(), "ref" to file.commit, accept = GitHubClient.ACCEPT_HTML)
    }

    val notebook: Loader<Notebook> = freshLoader {
        val text = (loadedFile().body as? FileBody.Text)?.text.orEmpty()
        parseNotebook(text).withRenderedMarkdown { github.renderMarkdown(it) }
    }

    val bytes: Loader<ByteArray> = freshLoader {
        val file = loadedFile()
        github.getBytes(file.location.contentsPath(), "ref" to file.commit, accept = ACCEPT_BYTES)
    }

    val contributors: Loader<List<Contributor>> = freshLoader {
        val location = loadedFile().location
        val query = FileContributorsQuery(repo.owner, repo.name, location.commitExpression, location.path)
        val commits = github.query(query).repository?.`object`?.onCommit?.history?.nodes.orEmpty()
        commits.flatMap { commit -> commit?.authors?.nodes.orEmpty().mapNotNull { it?.commitPerson?.toPerson() } }
            .groupBy { it.displayName }
            .map { (_, same) -> Contributor(same.first(), same.size) }
            .sortedByDescending { it.commits }
    }

    init {
        changes.of(repo).onEach {
            file.refresh()
        }.launchIn(viewModelScope)
        // The previews were made from the version before.
        file.settled().distinctUntilChangedBy { it.blob }.drop(1).onEach { preview(it)?.refresh() }.launchIn(viewModelScope)
    }

    private suspend fun loadedFile(): FileContent = file.settled().first()

    private fun preview(file: FileContent): Loader<*>? = when (file.kind) {
        FileKind.Image -> bytes
        FileKind.Notebook -> notebook
        FileKind.Markup -> html
        else -> null
    }

    private fun load(location: Location): Flow<Cached<FileContent>> =
        github.cachedQuery(FileContentQuery(repo.owner, repo.name, location.commitExpression, location.path)).map {
            val content = it.value.toFileContent(location)
            if (it.isFresh && content.body != FileBody.Folder) recents.addFile(repo, location.path)
            Cached(content.withLongText(github), it.isFresh)
        }

    fun download(file: FileContent) {
        val url = "${github.host.apiUrl}/${file.location.contentsPath()}?ref=${file.commit}"
        files.download(url, file.name, GitHubClient.ACCEPT_RAW)
        showMessage("Downloading ${file.name}")
    }
}
