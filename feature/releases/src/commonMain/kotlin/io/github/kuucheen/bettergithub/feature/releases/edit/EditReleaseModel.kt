package io.github.kuucheen.bettergithub.feature.releases.edit

import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.common.formatBytes
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.feature.releases.RefKind
import io.github.kuucheen.bettergithub.feature.releases.RefSearch
import io.github.kuucheen.bettergithub.feature.releases.ReleaseChanges
import io.github.kuucheen.bettergithub.feature.releases.graphql.ReleaseFormOptionsQuery
import io.github.kuucheen.bettergithub.feature.releases.releases.Asset
import io.github.kuucheen.bettergithub.feature.releases.releases.ReleaseFiles
import io.github.kuucheen.bettergithub.feature.releases.releases.ReleaseInfo
import io.github.kuucheen.bettergithub.feature.releases.releases.findRelease
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.mimeType
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.io.IOException
import kotlinx.serialization.Serializable

/** What there is to choose from. [existing] is the release being edited, or null for a new one. */
data class ReleaseFormOptions(val existing: ReleaseInfo?, val defaultBranch: String, val discussionCategories: List<String>)

data class ReleaseAttachments(val uploaded: List<Asset> = emptyList(), val waiting: List<PlatformFile> = emptyList())

@Serializable
private data class GeneratedNotes(val name: String, val body: String)

/** Creates a release, or edits the one of [tag]. A tag without a release starts a new release for it. */
class EditReleaseModel(
    private val repo: RepoId,
    private val tag: String?,
    private val github: GitHubClient,
    private val changes: ReleaseChanges,
) : ScreenModel() {
    private val _form = MutableStateFlow(ReleaseForm(tag = tag.orEmpty()))
    val form: StateFlow<ReleaseForm> = _form.asStateFlow()

    private val _attachments = MutableStateFlow(ReleaseAttachments())
    val attachments: StateFlow<ReleaseAttachments> = _attachments.asStateFlow()

    private val _saved = MutableStateFlow<String?>(null)

    /** The tag of the release after it was saved. */
    val saved: StateFlow<String?> = _saved.asStateFlow()

    val tags = RefSearch(viewModelScope, repo, RefKind.Tag, github)
    val branches = RefSearch(viewModelScope, repo, RefKind.Branch, github)

    /** The release on GitHub. It exists from the first attempt to save, even if uploading a file failed afterwards. */
    private var stored: ReleaseFiles? = null

    /** Files whose upload was started before. */
    private val attempted = mutableSetOf<PlatformFile>()

    val options: Loader<ReleaseFormOptions> = freshLoader { loadOptions() }

    private suspend fun loadOptions(): ReleaseFormOptions = coroutineScope {
        val existing = async { tag?.let { github.findRelease(repo, it) } }
        val repository = github.query(ReleaseFormOptionsQuery(repo.owner, repo.name)).repository ?: throw GitHubException.NotFound()
        val categories = repository.discussionCategories.nodes.orEmpty().mapNotNull { it?.name }.takeIf { repository.hasDiscussionsEnabled }
        val options = ReleaseFormOptions(existing.await(), repository.defaultBranchRef?.name ?: "main", categories.orEmpty())
        fillForm(options.existing)
        options
    }

    private suspend fun fillForm(existing: ReleaseInfo?) {
        if (existing == null) {
            _form.update { it.copy(isLatest = true) }
            return
        }
        val files = github.get<ReleaseFiles>("/repos/$repo/releases/${existing.databaseId}")
        stored = files
        _attachments.value = ReleaseAttachments(files.assets.filter { it.state == "uploaded" })
        _form.value = ReleaseForm(
            tag = files.tagName,
            target = files.targetCommitish.takeIf { files.draft },
            title = files.name.orEmpty(),
            notes = files.body.orEmpty(),
            isPrerelease = files.prerelease,
            isLatest = if (files.draft) true else existing.isLatest,
        )
    }

    fun edit(change: (ReleaseForm) -> ReleaseForm) = _form.update(change)

    /** Lets GitHub list the merged pull requests and contributors since [previousTag], or since the release before if null. */
    fun generateNotes(previousTag: String?) {
        val form = form.value
        action(GENERATE) {
            val body = jsonBody("tag_name" to form.tag, "target_commitish" to form.target, "previous_tag_name" to previousTag)
            val generated = github.post<GeneratedNotes>("/repos/$repo/releases/generate-notes", body)
            edit {
                it.copy(
                    title = it.title.ifBlank { generated.name },
                    notes = if (it.notes.isBlank()) generated.body else it.notes.trimEnd() + "\n\n" + generated.body,
                )
            }
        }
    }

    fun attach(files: List<PlatformFile>) {
        val (small, big) = files.partition { it.size() <= LARGEST_FILE }
        if (big.isNotEmpty()) showMessage("${big.first().name} is too big. Files can have up to ${formatBytes(LARGEST_FILE)} here.")
        _attachments.update { it.copy(waiting = it.waiting + small) }
    }

    fun detach(file: PlatformFile) = _attachments.update { it.copy(waiting = it.waiting - file) }

    fun deleteAsset(asset: Asset) {
        _attachments.update { it.copy(uploaded = it.uploaded - asset) }
        action(
            "delete:${asset.id}", onError = { _attachments.update { it.copy(uploaded = it.uploaded + asset) } },
        ) { github.delete("/repos/$repo/releases/assets/${asset.id}") }
    }

    /** New releases stay drafts until their files are uploaded, so that nobody sees them incomplete. */
    fun save(asDraft: Boolean) {
        val form = form.value
        action(if (asDraft) SAVE_DRAFT else SAVE) {
            val isPublic = stored?.draft == false
            val uploadFirst = !asDraft && !isPublic && attachments.value.waiting.isNotEmpty()
            val release = store(form, asDraft || uploadFirst)
            uploadWaiting(release)
            if (uploadFirst) store(form, asDraft = false)
            changes.notify("$repo")
            _saved.value = release.tagName
        }
    }

    private suspend fun store(form: ReleaseForm, asDraft: Boolean): ReleaseFiles {
        val current = stored
        val request = form.toRequest(asDraft)
        val release = if (current == null) {
            github.post<ReleaseFiles>("/repos/$repo/releases", request)
        } else {
            github.patch<ReleaseFiles>("/repos/$repo/releases/${current.id}", request)
        }
        stored = release
        return release
    }

    private suspend fun uploadWaiting(release: ReleaseFiles) {
        // The address ends with a template for its parameters: `…/assets{?name,label}`.
        val address = release.uploadUrl.substringBefore('{')
        for (file in attachments.value.waiting) {
            showMessage("Uploading ${file.name}")
            if (!attempted.add(file)) removeUnfinished(release, file.name)
            val type = file.mimeType()?.toString() ?: "application/octet-stream"
            val asset = github.upload<Asset>("$address?name=${file.name.encodeURLParameter()}", file.readOrFail(), type)
            _attachments.update { ReleaseAttachments(it.uploaded + asset, it.waiting - file) }
        }
    }

    /** What is left of an upload that broke off would block the name of the file. GitHub puts dots in place of spaces. */
    private suspend fun removeUnfinished(release: ReleaseFiles, name: String) =
        github.get<ReleaseFiles>("/repos/$repo/releases/${release.id}").assets
            .filter { it.state != "uploaded" && it.name == name.replace(' ', '.') }
            .forEach { github.delete("/repos/$repo/releases/assets/${it.id}") }

    private suspend fun PlatformFile.readOrFail(): ByteArray = try {
        readBytes()
    } catch (e: IOException) {
        throw GitHubException.Unexpected("$name can't be read any more. Remove it and attach it again.", e)
    }

    companion object {
        /** Files are read into memory, of which phones don't have much. */
        const val LARGEST_FILE = 100_000_000L
        const val SAVE = "save"
        const val SAVE_DRAFT = "save-draft"
        const val GENERATE = "generate"
    }
}
