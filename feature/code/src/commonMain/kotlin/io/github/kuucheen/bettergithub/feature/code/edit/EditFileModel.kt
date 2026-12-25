package io.github.kuucheen.bettergithub.feature.code.edit

import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.Cached
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.code.file.FileBody
import io.github.kuucheen.bettergithub.feature.code.file.FileContent
import io.github.kuucheen.bettergithub.feature.code.file.toFileContent
import io.github.kuucheen.bettergithub.feature.code.file.withLongText
import io.github.kuucheen.bettergithub.feature.code.graphql.FileContentQuery
import io.github.kuucheen.bettergithub.feature.code.push.Pusher
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.RefResolver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

class EditFileModel(
    private val route: Route.EditFile,
    private val github: GitHubClient,
    private val resolver: RefResolver,
    private val drafts: DraftStore,
    private val pusher: Pusher,
) : ScreenModel() {
    private val repo = route.repo
    private val draftKey = "${if (route.isNew) "new" else "edit"}:$repo:${route.ref}:${route.path}"

    val draft: Loader<FileDraft> = freshLoader { if (route.isNew) newFile() else existingFile() }

    /** The text as GitHub renders it, for Markdown files. */
    val preview: Loader<String> = freshLoader {
        val text = draft.state.value.valueOrNull?.currentText.orEmpty()
        if (text.isBlank()) "" else github.renderMarkdown(text, "$repo")
    }

    private var isCommitted = false

    /** Keeps the changes on this device until they are committed, below the hash of the version they belong to, or the name of a new file. */
    fun save(draft: FileDraft) {
        if (isCommitted || draft.currentText == draft.originalText) {
            drafts.clear(draftKey)
        } else {
            drafts.set(draftKey, "${if (draft.isNew) draft.path else draft.basedOn.orEmpty()}\n${draft.currentText}")
        }
    }

    /** The screen saves once more when it closes, which must not bring the draft back. */
    fun forgetDraft() {
        isCommitted = true
        drafts.clear(draftKey)
    }

    private fun saved(): SavedText? = drafts.get(draftKey).ifEmpty { null }?.let { stored ->
        val note = stored.substringBefore('\n').ifEmpty { null }
        SavedText(stored.substringAfter('\n'), basedOn = note.takeIf { !route.isNew }, path = note.takeIf { route.isNew })
    }

    private suspend fun newFile(): FileDraft {
        // Nobody should find out after typing everything that it can't be committed.
        pusher.findTarget(repo, route.ref)
        return FileDraft(file = null, branch = route.ref, originalPath = suggestedPath(route.path), TextFormat(""), saved())
    }

    private suspend fun existingFile(): FileDraft {
        val file = resolver.locate(Location(
            repo,
            route.ref,
            route.path,
        )) { location -> flow { emit(Cached(load(location), isFresh = true)) } }.first().value
        val text = (file.body as? FileBody.Text)?.text ?: throw GitHubException.Validation("Only text files up to 4 MB can be edited here.")
        if (!file.isUtf8) {
            throw GitHubException.Validation("This file isn't encoded as UTF-8. Editing it here would damage it, so use Git instead.")
        }
        pusher.findTarget(repo, file.location.ref)
        val format = TextFormat(text)
        return FileDraft(file, branch = file.ref, originalPath = file.location.path, format, saved()?.takeIf { it.text != format.text })
    }

    private suspend fun load(location: Location): FileContent {
        val content = github.query(FileContentQuery(
            repo.owner,
            repo.name,
            location.commitExpression,
            location.path,
        )).toFileContent(location)
        return content.withLongText(github)
    }
}

/** Routes name either the folder for a new file, or the file itself. Those have an extension, or are known without one. */
internal fun suggestedPath(path: String): String {
    val name = path.substringAfterLast('/')
    val isFile = '.' in name && !name.startsWith('.') || name in setOf("LICENSE", "CODEOWNERS", "Dockerfile", "Makefile")
    return if (isFile || name.isEmpty()) path else "$path/"
}
