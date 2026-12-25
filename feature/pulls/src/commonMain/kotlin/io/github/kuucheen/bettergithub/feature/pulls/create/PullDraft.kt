package io.github.kuucheen.bettergithub.feature.pulls.create

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.conversation.MilestoneUi
import io.github.kuucheen.bettergithub.core.conversation.ProjectUi
import io.github.kuucheen.bettergithub.core.data.DraftStore

/** Everything besides the text that github.com shows next to a new pull request. */
@Immutable
data class PullExtras(
    val reviewers: List<ActorUi> = emptyList(),
    val assignees: List<ActorUi> = emptyList(),
    val labels: List<LabelUi> = emptyList(),
    val projects: List<ProjectUi> = emptyList(),
    val milestone: MilestoneUi? = null,
)

/** The pull request somebody is writing. What they typed is stored, so that it survives leaving the screen. */
@Stable
class PullDraft(private val drafts: DraftStore) {
    var title by mutableStateOf("")
        private set
    var body by mutableStateOf("")
        private set
    var isDraft by mutableStateOf(false)
    var maintainersCanPush by mutableStateOf(true)
    var extras by mutableStateOf(PullExtras())

    private var key = ""
    private var suggestion = PullText("", "")

    /** Fills in the stored text for the branches called [key], or a [suggested] one. Keeps what was typed since opening the page. */
    fun open(key: String, suggested: PullText) {
        val isUntouched = title == suggestion.title && body == suggestion.body
        this.key = key
        suggestion = suggested
        if (!isUntouched) return store()
        title = drafts.get(titleKey).ifEmpty { suggested.title }
        body = drafts.get(bodyKey).ifEmpty { suggested.body }
    }

    fun changeTitle(value: String) {
        title = value
        store()
    }

    fun changeBody(value: String) {
        body = value
        store()
    }

    fun clear() {
        drafts.clear(titleKey)
        drafts.clear(bodyKey)
    }

    private fun store() {
        if (title == suggestion.title) drafts.clear(titleKey) else drafts.set(titleKey, title)
        if (body == suggestion.body) drafts.clear(bodyKey) else drafts.set(bodyKey, body)
    }

    private val titleKey get() = "new-pull:$key:title"
    private val bodyKey get() = "new-pull:$key:body"
}
