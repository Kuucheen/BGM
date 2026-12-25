package io.github.kuucheen.bettergithub.feature.issues.create

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.IssueTypeUi
import io.github.kuucheen.bettergithub.core.conversation.LabelUi
import io.github.kuucheen.bettergithub.core.conversation.MilestoneUi
import io.github.kuucheen.bettergithub.core.conversation.ProjectUi
import io.github.kuucheen.bettergithub.core.data.DraftStore
import kotlinx.serialization.json.put

/** What is set next to the text of a new issue. */
@Immutable
data class IssueExtras(
    val labels: List<LabelUi> = emptyList(),
    val assignees: List<ActorUi> = emptyList(),
    val milestone: MilestoneUi? = null,
    val type: IssueTypeUi? = null,
    val projects: List<ProjectUi> = emptyList(),
)

/**
 * The issue somebody is writing. What was typed is stored with every change and is still there after leaving the screen.
 * With [ignoreStored] the given texts win over what was stored before.
 */
@Stable
class IssueDraft internal constructor(
    val template: IssueTemplate?,
    private val key: String,
    private val drafts: DraftStore,
    initialTitle: String,
    initialBody: String,
    ignoreStored: Boolean = false,
) {
    private val form = (template as? IssueTemplate.Form)?.form
    private val store = if (ignoreStored) null else drafts

    var title: String by mutableStateOf(store?.get("$key:title").orEmpty().ifEmpty { initialTitle })
        private set
    var body: String by mutableStateOf(store?.get("$key:body").orEmpty().ifEmpty { initialBody })
        private set
    var extras: IssueExtras by mutableStateOf(IssueExtras())

    /** How often the user tried to send the issue. */
    var attempts: Int by mutableIntStateOf(0)
        private set

    /** What is missing is only marked after the first attempt. */
    val showsErrors: Boolean get() = attempts > 0

    private val answers = mutableStateMapOf<String, FormValue>().apply {
        form?.fields.orEmpty().forEach { field -> put(field.id, field.decode(drafts.get("$key:field:${field.id}")) ?: field.initial) }
    }

    fun changeTitle(text: String) {
        title = text
        drafts.set("$key:title", text)
    }

    fun changeBody(text: String) {
        body = text
        drafts.set("$key:body", text)
    }

    fun answer(field: FormElement.Field): FormValue = answers[field.id] ?: field.initial

    fun changeAnswer(field: FormElement.Field, value: FormValue) {
        answers[field.id] = value
        drafts.set("$key:field:${field.id}", value.encode())
    }

    /** What is wrong with the answer, once the user tried to send the form. */
    fun errorFor(field: FormElement.Field): String? = if (showsErrors) field.errorFor(answer(field)) else null

    /** True when everything required is filled in. Otherwise the missing answers are marked. */
    fun validate(): Boolean {
        attempts++
        return title.isNotBlank() && form?.fields.orEmpty().all { it.errorFor(answer(it)) == null }
    }

    /** The Markdown that is sent to GitHub. */
    fun text(): String = form?.toBody(answers) ?: body

    fun forget() {
        listOf("title", "body").forEach { drafts.clear("$key:$it") }
        form?.fields.orEmpty().forEach { drafts.clear("$key:field:${it.id}") }
    }
}

/** Choices are stored as the positions of the options. */
internal fun FormValue.encode(): String = when (this) {
    is FormValue.Text -> text
    is FormValue.Choice -> indices.sorted().joinToString(",")
}

/** Null when nothing usable is stored, for example because the form was changed since. */
internal fun FormElement.Field.decode(stored: String): FormValue? {
    if (stored.isEmpty()) return null
    val options = when (input) {
        is FormInput.Dropdown -> input.options.size
        is FormInput.Checkboxes -> input.options.size
        else -> return FormValue.Text(stored)
    }
    return FormValue.Choice(stored.split(',').mapNotNull { it.toIntOrNull() }.filter { it in 0 until options }.toSet())
}
