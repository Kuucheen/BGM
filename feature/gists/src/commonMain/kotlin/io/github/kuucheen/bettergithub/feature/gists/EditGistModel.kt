package io.github.kuucheen.bettergithub.feature.gists

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.gists.graphql.GistQuery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class SavedGist(val id: String)

/** Creates a gist, or edits the one called [name]. What the user typed survives leaving the screen. */
class EditGistModel(
    private val name: String?,
    private val github: GitHubClient,
    private val drafts: DraftStore,
    private val changes: GistChanges,
) : ScreenModel() {
    private val draftKey = "gist:${name ?: "new"}"

    private val _draft = MutableStateFlow(GistDraft())
    val draft: StateFlow<GistDraft> = _draft.asStateFlow()

    private val _restored = MutableStateFlow(false)

    /** True while the editor shows changes from an earlier visit. */
    val restored: StateFlow<Boolean> = _restored.asStateFlow()

    /** What is on GitHub, or null until it is loaded. */
    private var original: GistDraft? = null

    /** Loads what is edited. The value itself lives in [draft]. */
    val source: Loader<Unit> = freshLoader {
        val current = if (name == null) GistDraft() else load(name)
        original = current
        val stored = stored()?.takeIf { it.isChanged && it.isBasedOn(current) }
        _restored.value = stored != null
        _draft.value = stored ?: current
        viewModelScope.launch { _draft.debounce(500).collect { store() } }
    }

    fun edit(change: (GistDraft) -> GistDraft) = _draft.update(change)

    fun discard() {
        _draft.value = original ?: return
        _restored.value = false
        drafts.clear(draftKey)
    }

    fun save(onSaved: (name: String) -> Unit) = action(SAVE) {
        val draft = _draft.value
        val saved = if (name == null) {
            github.post<SavedGist>("/gists", draft.createBody())
        } else {
            github.patch<SavedGist>("/gists/$name", draft.updateBody())
        }
        _draft.value = GistDraft()
        drafts.clear(draftKey)
        changes.publish(GistChange.Saved)
        if (viewModelScope.isActive) onSaved(saved.id)
    }

    override fun onCleared() = store()

    private suspend fun load(name: String): GistDraft {
        val viewer = github.query(GistQuery(name)).viewer
        return (viewer.gist ?: throw GitHubException.NotFound()).toDetails(viewer.login).toDraft()
    }

    private fun store() {
        // Without this, leaving before the gist is loaded would replace the draft by an empty one.
        if (original == null) return
        val draft = _draft.value
        drafts.set(draftKey, if (draft.isChanged) Json.encodeToString(draft) else "")
    }

    private fun stored(): GistDraft? =
        drafts.get(draftKey).ifEmpty { null }?.let { runCatching { Json.decodeFromString<GistDraft>(it) }.getOrNull() }

    /** Changes to an older version of the gist would undo what happened since. */
    private fun GistDraft.isBasedOn(current: GistDraft): Boolean {
        val saved = files.filter { !it.isNew }.associate { it.savedName to it.savedContent }
        return savedDescription == current.savedDescription &&
            (saved.keys + removed) == current.files.map { it.savedName }.filterNotNull().toSet() &&
            current.files.all { it.savedName in removed || saved[it.savedName] == it.savedContent }
    }

    companion object {
        const val SAVE = "save"
    }
}
