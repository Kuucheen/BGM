package io.github.kuucheen.bettergithub.feature.releases.tags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.data.FileActions
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SearchInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberRepoHeader
import io.github.kuucheen.bettergithub.feature.releases.ReleaseChanges
import io.github.kuucheen.bettergithub.feature.releases.graphql.DeleteTagMutation
import io.github.kuucheen.bettergithub.feature.releases.graphql.TagsQuery
import io.github.kuucheen.bettergithub.feature.releases.releases.ReleasesTopBar
import io.github.kuucheen.bettergithub.feature.releases.releases.SourceArchive
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

data class TagInfo(
    val id: String,
    val name: String,
    val message: String?,
    val commit: String?,
    val shortCommit: String?,
    val date: Instant?,
    val isVerified: Boolean,
)

class TagsModel(
    private val repo: RepoId,
    private val github: GitHubClient,
    private val files: FileActions,
    changes: ReleaseChanges,
) : ScreenModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val tags: Pager<TagInfo> = pager(TagInfo::id) { cursor ->
        val refs = github.query(TagsQuery(repo.owner, repo.name, query.value.trim().ifEmpty { null }, cursor)).repository?.refs
            ?: throw GitHubException.NotFound()
        Page(
            refs.nodes.orEmpty().mapNotNull { it?.toInfo() }, refs.pageInfo.endCursor.takeIf { refs.pageInfo.hasNextPage }, refs.totalCount,
        )
    }

    init {
        changes.of("$repo").onEach { tags.refresh() }.launchIn(viewModelScope)
        viewModelScope.launch { query.drop(1).debounce(300.milliseconds).collect { tags.refresh(clear = true) } }
    }

    fun search(text: String) {
        _query.value = text
    }

    fun download(tag: TagInfo, archive: SourceArchive) {
        val name = archive.fileName(repo, tag.name)
        files.download(archive.address(github.host.apiUrl, repo, tag.name), name)
        showMessage("Downloading $name")
    }

    fun delete(tag: TagInfo) {
        action("delete:${tag.id}") {
            github.mutate(DeleteTagMutation(tag.id))
            tags.update { it - tag }
            showMessage("Deleted ${tag.name}")
        }
    }

    /** Annotated tags are objects of their own that point to a commit; others are the commit itself. */
    private fun TagsQuery.Node.toInfo(): TagInfo {
        val annotated = target?.onTag
        val commit = target?.tagCommit ?: annotated?.target?.tagCommit
        return TagInfo(
            id = id,
            name = name,
            message = annotated?.message?.lineSequence()?.firstOrNull { it.isNotBlank() }?.takeIf { it != name },
            commit = commit?.oid,
            shortCommit = commit?.abbreviatedOid,
            date = commit?.committedDate,
            isVerified = commit?.signature?.isValid == true,
        )
    }
}

@Composable
fun TagsScreen(repo: RepoId, model: TagsModel = koinViewModel(key = "tags:$repo") { parametersOf(repo) }) {
    val query by model.query.collectAsStateWithLifecycle()
    val canWrite = rememberRepoHeader(repo)?.canWrite == true
    var deleting by remember { mutableStateOf<TagInfo?>(null) }
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        ReleasesTopBar(repo, isTags = true)
        SearchInput(query, model::search, Modifier.padding(16.dp), placeholder = "Find a tag")
        Divider()
        PagedList(
            model.tags,
            key = TagInfo::id,
            empty = {
                Blankslate(
                    if (query.isBlank()) "There aren't any tags here" else "No tags match your search", icon = Octicons.Tag24,
                )
            },
        ) { tag -> TagRow(repo, tag, canWrite, onDownload = { model.download(tag, it) }, onDelete = { deleting = tag }) }
    }
    deleting?.let { tag ->
        ConfirmDialog(
            title = "Delete tag ${tag.name}?",
            text = "This can't be undone here. A release made from this tag turns into a draft.",
            confirmText = "Delete this tag",
            onConfirm = { model.delete(tag) },
            onDismiss = { deleting = null },
            danger = true,
        )
    }
}

@Composable
private fun TagRow(repo: RepoId, tag: TagInfo, canWrite: Boolean, onDownload: (SourceArchive) -> Unit, onDelete: () -> Unit) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    val menu = buildList {
        add(MenuItem("Browse files", Octicons.Code16) { navigator.navigate(Route.Tree(repo, tag.name)) })
        tag.commit?.let { add(MenuItem("View commit", Octicons.GitCommit16) { navigator.navigate(Route.Commit(repo, it)) }) }
        add(MenuItem("Download zip", Octicons.FileZip16, startsGroup = true) { onDownload(SourceArchive.Zip) })
        add(MenuItem("Download tar.gz", Octicons.FileZip16) { onDownload(SourceArchive.Tar) })
        if (canWrite) {
            add(
                MenuItem("Create release", Octicons.Package16, startsGroup = true) {
                    navigator.navigate(Route.EditRelease(repo, tag.name))
                },
            )
            add(MenuItem("Delete tag", Octicons.Trash16, danger = true, onClick = onDelete))
        }
    }
    ActionListItem(
        onClick = { navigator.navigate(Route.Release(repo, tag.name)) },
        leading = { Octicon(Octicons.Tag16, null, tint = muted) },
        trailing = { ActionMenu(menu) { open -> KebabButton(open, contentDescription = "Options for ${tag.name}") } },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                tag.name,
                Modifier.weight(1f, fill = false),
                style = PrimerTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            if (tag.isVerified) Label("Verified", variant = LabelVariant.Success)
        }
        tag.message?.let {
            Text(
                it, style = PrimerTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tag.shortCommit.orEmpty(), style = PrimerTheme.typography.codeInline, color = muted)
            tag.date?.let { Text("· ${it.relativeTime()}", style = PrimerTheme.typography.caption, color = muted) }
        }
    }
}
