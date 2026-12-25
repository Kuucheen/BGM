package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.StateLabel
import io.github.kuucheen.bettergithub.core.designsystem.SubjectState
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.titleText
import kotlin.time.Instant
import kotlinx.coroutines.launch

/**
 * The top of an issue, pull request or discussion: title, number, state and who opened it when.
 *
 * [description] is the sentence after the author's name, for example "wants to merge 3 commits
 * into main"; by default it is "opened this". [badges] stand next to the state, for example the issue type.
 * Tapping a label calls [onLabelClick], which usually opens the list filtered by it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubjectHeader(
    title: String,
    number: Int,
    state: SubjectState,
    author: ActorUi,
    createdAt: Instant,
    modifier: Modifier = Modifier,
    description: List<EventText> = listOf(EventText.Plain("opened this")),
    labels: List<LabelUi> = emptyList(),
    onLabelClick: ((LabelUi) -> Unit)? = null,
    badges: (@Composable () -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().padding(16.dp), Arrangement.spacedBy(12.dp)) {
        SelectionContainer {
            Text(
                buildAnnotatedString {
                    append(titleText(title))
                    withStyle(SpanStyle(color = PrimerTheme.colors.foreground.muted)) { append(" #$number") }
                },
                style = PrimerTheme.typography.titleLarge,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            StateLabel(state)
            badges?.invoke()
        }
        EventLine(author, description, createdAt)
        if (labels.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                labels.forEach { label -> IssueLabel(label.name, label.color, onClick = onLabelClick?.let { { it(label) } }) }
            }
        }
    }
}


/** Changes the title of an issue, pull request or discussion. [onSave] throws a `GitHubException` to keep the dialog open. */
@Composable
fun EditTitleDialog(title: String, onSave: suspend (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(title) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val save: () -> Unit = {
        saving = true
        scope.launch {
            try {
                onSave(text.trim())
                onDismiss()
            } catch (e: GitHubException) {
                error = e.message
            } finally {
                saving = false
            }
        }
    }
    PrimerDialog(
        title = "Edit title",
        onDismiss = { if (!saving) onDismiss() },
        buttons = {
            Button("Cancel", onDismiss, enabled = !saving)
            Button("Save", save, variant = ButtonVariant.Primary, enabled = text.isNotBlank() && text.trim() != title, loading = saving)
        },
    ) {
        FormField("Title", error = error) { TextInput(text, { text = it }, enabled = !saving, minLines = 2) }
    }
}
