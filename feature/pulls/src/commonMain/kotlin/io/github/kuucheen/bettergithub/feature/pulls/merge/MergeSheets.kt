package io.github.kuucheen.bettergithub.feature.pulls.merge

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.CheckboxRow
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.RadioButton
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestMergeMethod
import io.github.kuucheen.bettergithub.feature.pulls.detail.PullDetail
import io.github.kuucheen.bettergithub.feature.pulls.list.selected

/**
 * Asks for the method, the commit message and the email address of a merge. [previous] is what the user entered for an
 * attempt that failed.
 */
@Composable
internal fun MergeSheet(
    status: MergeStatus,
    title: String,
    onDismiss: () -> Unit,
    previous: MergeChoice?,
    isDangerous: Boolean = false,
    confirmText: String? = null,
    onConfirm: (MergeChoice) -> Unit,
) {
    val firstMethod = previous?.method?.takeIf { it in status.methods } ?: status.methods.firstOrNull() ?: PullRequestMergeMethod.MERGE
    var method by rememberSaveable { mutableStateOf(firstMethod) }
    val suggested = status.messages[method]
    val text = previous?.takeIf { it.method == method }?.text ?: suggested
    var commitTitle by rememberSaveable(method) { mutableStateOf(text?.title.orEmpty()) }
    var commitBody by rememberSaveable(method) { mutableStateOf(text?.body.orEmpty()) }
    var email by rememberSaveable { mutableStateOf(status.commitEmails.firstOrNull()) }
    BottomSheet(onDismiss, title) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            if (status.methods.size > 1) MethodChoice(status.methods, method) { method = it }
            if (suggested != null) {
                FormField("Commit message") { TextInput(commitTitle, { commitTitle = it }, maxLines = 3, minLines = 2) }
                FormField("Extended description") {
                    TextInput(
                        commitBody,
                        { commitBody = it },
                        placeholder = "Add an optional extended description…",
                        minLines = 4,
                        maxLines = 12,
                    )
                }
            }
            // Rebasing keeps the authors of all commits, so there is nothing to choose.
            val hasEmail = method != PullRequestMergeMethod.REBASE
            if (status.commitEmails.size > 1 && hasEmail) {
                FormField("Commit email") {
                    ActionMenu(status.commitEmails.map { MenuItem(it, selected = it == email) { email = it } }) { open ->
                        Button(email.orEmpty(), open, trailingIcon = Octicons.TriangleDown16)
                    }
                }
            }
            Button(
                text = confirmText ?: method.confirmText,
                onClick = {
                    val message = suggested?.let { CommitText(commitTitle.trim(), commitBody.trim()) }
                    onConfirm(MergeChoice(method, message, email.takeIf { hasEmail }))
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth(),
                variant = if (isDangerous) ButtonVariant.Danger else ButtonVariant.Primary,
                enabled = suggested == null || commitTitle.isNotBlank(),
            )
        }
    }
}

@Composable
private fun MethodChoice(
    methods: List<PullRequestMergeMethod>,
    selected: PullRequestMergeMethod,
    onSelect: (PullRequestMergeMethod) -> Unit,
) {
    Column {
        methods.forEach { method ->
            Row(
                Modifier.fillMaxWidth().selectable(
                    method == selected,
                    role = Role.RadioButton,
                ) { onSelect(method) }.padding(vertical = 8.dp),
                Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(method == selected, onClick = null)
                Column(Modifier.weight(1f)) {
                    Text(method.title, style = PrimerTheme.typography.titleSmall)
                    Text(method.description, style = PrimerTheme.typography.bodySmall, color = PrimerTheme.colors.foreground.muted)
                }
            }
        }
    }
}

private val PullRequestMergeMethod.confirmText: String
    get() = if (this == PullRequestMergeMethod.MERGE) "Confirm merge" else "Confirm ${title.replaceFirstChar(Char::lowercase)}"

/** Prepares a pull request that undoes this one. */
@Composable
internal fun RevertSheet(pull: PullDetail, status: MergeStatus, model: MergeModel, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(model.failedRevert?.title ?: "Revert \"${pull.title}\"") }
    var body by rememberSaveable { mutableStateOf(model.failedRevert?.body ?: "Reverts ${pull.repo}#${pull.number}") }
    var isDraft by rememberSaveable { mutableStateOf(false) }
    BottomSheet(onDismiss, "Revert pull request") {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            FormField("Title", required = true) { TextInput(title, { title = it }, minLines = 2) }
            FormField("Description") { MarkdownEditor(body, { body = it }, repo = pull.repo, minLines = 4) }
            CheckboxRow("Create as draft", isDraft, { isDraft = it })
            Button(
                "Create pull request",
                {
                    model.revert(status, title.trim(), body, isDraft)
                    onDismiss()
                },
                Modifier.fillMaxWidth(),
                ButtonVariant.Primary,
                enabled = title.isNotBlank(),
            )
        }
    }
}
