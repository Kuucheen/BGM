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
import io.github.kuucheen.bettergithub.feature.code.shared.Location
import io.github.kuucheen.bettergithub.feature.code.shared.RefResolver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow

class EditFileModel(
    private val route: Route.EditFile,
    private val github: GitHubClient,
    private val resolver: RefResolver,
    private val drafts: DraftStore,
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

    /** Keeps the changes on this device until they are committed, below the hash of the version they belong to. */
    fun save(draft: FileDraft) {
        if (isCommitted || draft.currentText == draft.originalText) {
            drafts.clear(draftKey)
        } else {
            drafts.set(draftKey, "${draft.file?.blob.orEmpty()}\n${draft.currentText}")
        }
    }

    /** The screen saves once more when it closes, which must not bring the draft back. */
    fun forgetDraft() {
        isCommitted = true
        drafts.clear(draftKey)
    }

    /** The hash and the text that [save] stored. */
    private fun saved(): Pair<String, String>? =
        drafts.get(draftKey).ifEmpty { null }?.let { it.substringBefore('\n') to it.substringAfter('\n') }

    private fun newFile() = FileDraft(
        file = null,
        branch = route.ref,
        originalPath = if (route.path.isEmpty()) "" else "${route.path}/",
        originalText = "",
        usesCrLf = false,
        restoredText = saved()?.second,
    )

    private suspend fun existingFile(): FileDraft {
        val file = resolver.locate(Location(
            repo,
            route.ref,
            route.path,
        )) { location -> flow { emit(Cached(load(location), isFresh = true)) } }.first().value
        val text = (file.body as? FileBody.Text)?.text ?: throw GitHubException.Validation("Only text files up to 4 MB can be edited here.")
        val saved = saved()
        val normalized = text.replace("\r\n", "\n")
        return FileDraft(
            file = file,
            branch = file.ref,
            originalPath = file.location.path,
            originalText = normalized,
            usesCrLf = "\r\n" in text,
            restoredText = saved?.second.takeIf { it != normalized },
            isOutdated = saved != null && saved.first != file.blob,
        )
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
