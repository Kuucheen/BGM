package io.github.kuucheen.bettergithub.feature.discussions.create

import androidx.compose.runtime.Stable
import io.github.kuucheen.bettergithub.core.conversation.form.FormDraft
import io.github.kuucheen.bettergithub.core.data.DraftStore
import io.github.kuucheen.bettergithub.feature.discussions.CategoryUi

/** The discussion somebody is writing in a [category]. Categories with a [form] have questions instead of a single text. */
@Stable
class DiscussionDraft internal constructor(
    val category: CategoryUi,
    val form: DiscussionForm?,
    key: String,
    drafts: DraftStore,
) : FormDraft(form?.elements, key, drafts, initialTitle = form?.title.orEmpty()) {
    /** Unlike issues, discussions need a text. */
    override fun validate(): Boolean = super.validate() && (form != null || body.isNotBlank())
}
