package io.github.kuucheen.bettergithub.feature.copilot.spaces

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.common.formatNumber
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.feature.copilot.shared.FormPage

/** Creates or edits a Space. */
@Composable
internal fun SpaceForm(
    title: String,
    initial: SpaceDraft,
    isOrg: Boolean,
    saving: Boolean,
    onSave: (SpaceDraft) -> Unit,
    onClose: () -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    val tooLong = draft.instructions.length > SpaceDraft.MAX_INSTRUCTIONS
    FormPage(
        title = title,
        submitText = "Save",
        onSubmit = { onSave(draft) },
        onClose = onClose,
        canSubmit = draft.canSave && draft != initial,
        submitting = saving,
    ) {
        FormField("Name", required = true) { TextInput(draft.name, { draft = draft.copy(name = it) }, placeholder = "Name") }
        FormField("Description") {
            TextInput(draft.description, { draft = draft.copy(description = it) }, placeholder = "What is this Space for?", minLines = 2)
        }
        FormField(
            "Instructions",
            hint = "Copilot follows them in every chat of this Space.",
            error = "Use at most ${formatNumber(SpaceDraft.MAX_INSTRUCTIONS)} characters.".takeIf { tooLong },
        ) {
            TextInput(
                draft.instructions,
                { draft = draft.copy(instructions = it) },
                placeholder = "You are an expert in…",
                minLines = 6,
                isError = tooLong,
            )
        }
        CheckboxRow(
            if (isOrg) "Share with the organization" else "Public",
            draft.isShared,
            { draft = draft.copy(isShared = it) },
            description = (if (isOrg) "All members can use it." else "Everyone on GitHub can see it.") + " Otherwise only collaborators can.",
        )
    }
}
