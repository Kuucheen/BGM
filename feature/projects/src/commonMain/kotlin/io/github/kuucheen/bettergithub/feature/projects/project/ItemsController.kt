package io.github.kuucheen.bettergithub.feature.projects.project

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.feature.projects.api.ItemApi
import io.github.kuucheen.bettergithub.feature.projects.api.ItemText
import io.github.kuucheen.bettergithub.feature.projects.model.FieldValue
import io.github.kuucheen.bettergithub.feature.projects.model.LinkedRepo
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectField
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectItem
import io.github.kuucheen.bettergithub.feature.projects.view.idBefore
import io.github.kuucheen.bettergithub.feature.projects.view.moved
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The items of a project, as far as they are loaded. */
@Immutable
data class ItemsState(
    val items: List<ProjectItem> = emptyList(),
    val total: Int? = null,
    val loading: Boolean = true,
    val error: GitHubException? = null,
)

/** What to put into a project. */
sealed interface NewItem {
    data class Draft(val title: String) : NewItem
    data class Existing(val contentId: String) : NewItem
    data class NewIssue(val repositoryId: String, val title: String, val body: String) : NewItem
}

/** Loads all items of a project and changes them. Changes show right away and are taken back if GitHub refuses them. */
class ItemsController(
    private val api: ItemApi,
    private val project: () -> Project?,
    private val scope: CoroutineScope,
    private val showMessage: (String) -> Unit,
) {
    private val _state = MutableStateFlow(ItemsState())
    val state: StateFlow<ItemsState> = _state.asStateFlow()

    private var cursor: String? = null
    private var loading: Job? = null

    /** Changes reach GitHub one after another, in the order the user made them. */
    private val queue = Mutex()

    /** What GitHub has in a field while changes of it are on their way. */
    private class Edit(var saved: FieldValue?) {
        var waiting = 0
    }

    private val edits = mutableMapOf<Pair<String, String>, Edit>()

    /** What changed on screen since a reload began. Its answer may be older than that. */
    private var changesSinceReload: MutableList<(List<ProjectItem>) -> List<ProjectItem>>? = null

    /** Loads everything again. Items that are already on screen stay there until all new ones have arrived. */
    fun refresh() {
        loading?.cancel()
        cursor = null
        loading = scope.launch { if (_state.value.items.isEmpty()) loadPages() else reload() }
    }

    /** Continues after an error. */
    fun retry() {
        if (cursor == null) return refresh()
        loading?.cancel()
        loading = scope.launch { loadPages() }
    }

    private suspend fun loadPages() = loading {
        do {
            val page = api.page(requireId(), cursor)
            cursor = page.nextCursor
            _state.update { it.copy(items = (it.items + page.items).distinctBy(ProjectItem::id), total = page.totalCount) }
        } while (page.nextCursor != null)
    }

    private suspend fun reload() = loading {
        val items = mutableListOf<ProjectItem>()
        val changes = mutableListOf<(List<ProjectItem>) -> List<ProjectItem>>()
        changesSinceReload = changes
        try {
            var next: String? = null
            do {
                val page = api.page(requireId(), next)
                items += page.items
                next = page.nextCursor
            } while (next != null)
            val current = changes.fold(items.distinctBy(ProjectItem::id)) { list, change -> change(list) }
            _state.update { it.copy(items = current, total = items.size) }
        } finally {
            if (changesSinceReload === changes) changesSinceReload = null
        }
    }

    private suspend fun loading(load: suspend () -> Unit) {
        _state.update { it.copy(loading = true, error = null) }
        val error = try {
            load()
            null
        } catch (e: GitHubException) {
            e
        }
        _state.update { it.copy(loading = false, error = error) }
    }

    fun setValue(item: ProjectItem, field: ProjectField, value: FieldValue?) {
        val old = (find(item.id) ?: item).valueOf(field)
        if (old == value) return
        replace(item.id) { it.with(field, value) }
        val key = item.id to field.id
        val edit = edits.getOrPut(key) { Edit(old) }
        edit.waiting++
        change(undo = {
            // While a later change of the same field waits, it stays on screen.
            if (--edit.waiting == 0) {
                edits -= key
                replace(item.id) { it.with(field, edit.saved) }
            }
        }) { projectId ->
            api.setValue(projectId, (find(item.id) ?: item).with(field, edit.saved), field, value)
            edit.saved = value
            if (--edit.waiting == 0) edits -= key
        }
    }

    /** Puts [item] behind the one with the id [afterId], or first when that is null. */
    fun move(item: ProjectItem, afterId: String?) {
        val before = _state.value.items.idBefore(item.id)
        if (before == afterId || item.id == afterId) return
        changeItems { it.moved(item.id, afterId) }
        change(undo = { changeItems { it.moved(item.id, before) } }) { api.move(it, item.id, afterId) }
    }

    fun archive(item: ProjectItem) = remove(item, "Archived \"${item.title}\"") { api.archive(it, item.id) }

    fun delete(item: ProjectItem) = remove(item, "Removed \"${item.title}\"") { api.delete(it, item.id) }

    private fun remove(item: ProjectItem, message: String, block: suspend (projectId: String) -> Unit) {
        val before = _state.value.items.idBefore(item.id)
        changeItems { items -> items.filter { it.id != item.id } }
        change(undo = { changeItems { (it + item).moved(item.id, before) } }) {
            block(it)
            showMessage(message)
        }
    }

    /** Adds an item and gives it [values], for example the status of the column it was added to. [onEnd] is told whether it worked. */
    fun add(new: NewItem, values: Map<ProjectField, FieldValue>, onEnd: (Boolean) -> Unit) {
        change(undo = { onEnd(false) }) {
            val item = when (new) {
                is NewItem.Draft -> api.addDraft(it, new.title)
                is NewItem.Existing -> api.addContent(it, new.contentId)
                is NewItem.NewIssue -> api.createIssue(it, new.repositoryId, new.title, new.body)
            }
            show(item)
            onEnd(true)
            values.forEach { (field, value) -> if (item.canEdit(field)) setValue(item, field, value) }
        }
    }

    /** Shows an item that has come into the project, for example from the archive. */
    fun show(item: ProjectItem) = changeItems { items -> items.filter { it.id != item.id } + item }

    fun convertToIssue(item: ProjectItem, repo: LinkedRepo) {
        change {
            val issue = api.convertToIssue(item.id, repo.id)
            replace(item.id) { issue }
            showMessage("Created ${repo.repo}#${issue.number}")
        }
    }

    suspend fun text(item: ProjectItem): ItemText? = item.contentId?.let { api.text(it) }

    /** [onEnd] is called whether it worked or not, [onDone] only when it did. */
    fun editDraftText(item: ProjectItem, body: String, onEnd: () -> Unit, onDone: (ItemText) -> Unit) {
        change(undo = onEnd) {
            onDone(api.editDraftText(item, body))
            onEnd()
        }
    }

    fun find(itemId: String): ProjectItem? = _state.value.items.firstOrNull { it.id == itemId }

    private fun replace(itemId: String, change: (ProjectItem) -> ProjectItem) =
        changeItems { items -> items.map { if (it.id == itemId) change(it) else it } }

    private fun changeItems(change: (List<ProjectItem>) -> List<ProjectItem>) {
        changesSinceReload?.add(change)
        _state.update { it.copy(items = change(it.items)) }
    }

    private fun change(undo: () -> Unit = {}, block: suspend (projectId: String) -> Unit) {
        scope.launch {
            // What the user did is sent even if they leave the project right away.
            withContext(NonCancellable) {
                queue.withLock {
                    try {
                        block(requireId())
                    } catch (e: GitHubException) {
                        undo()
                        showMessage(e.explanation)
                    }
                }
            }
        }
    }

    private fun requireId(): String = project()?.id ?: throw GitHubException.NotFound()
}

/** The message for the user, including what to do about a token that isn't allowed to change projects. */
internal val GitHubException.explanation: String
    get() = if (this is GitHubException.Forbidden && "project" in missingScopes) {
        "Your token can't change projects. Sign in again with the scope \"project\"."
    } else {
        message
    }
