package io.github.kuucheen.bettergithub.feature.issues.create

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.IssueTypeUi
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.conversation.MilestoneUi
import io.github.kuucheen.bettergithub.core.conversation.ProjectUi
import io.github.kuucheen.bettergithub.core.conversation.form.FormDraft
import io.github.kuucheen.bettergithub.core.data.DraftStore

/** What is set next to the text of a new issue. */
@Immutable
data class IssueExtras(
    val labels: List<LabelUi> = emptyList(),
    val assignees: List<ActorUi> = emptyList(),
    val milestone: MilestoneUi? = null,
    val type: IssueTypeUi? = null,
    val projects: List<ProjectUi> = emptyList(),
)

/** The issue somebody is writing. */
@Stable
class IssueDraft internal constructor(
    val template: IssueTemplate?,
    key: String,
    drafts: DraftStore,
    initialTitle: String,
    initialBody: String,
    ignoreStored: Boolean = false,
) : FormDraft((template as? IssueTemplate.Form)?.form?.elements, key, drafts, initialTitle, initialBody, ignoreStored) {
    var extras: IssueExtras by mutableStateOf(IssueExtras())
}
