package io.github.kuucheen.bettergithub.feature.issues.milestones

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.ui.CalendarMonth
import io.github.kuucheen.bettergithub.core.ui.formatDay
import kotlinx.datetime.LocalDate

private val DaySaver = Saver<LocalDate?, String>(
    save = { it?.toString().orEmpty() },
    restore = { if (it.isEmpty()) null else LocalDate.parse(it) },
)

/** The form for a new milestone, or for changing [milestone]. */
@Composable
internal fun MilestoneEditor(milestone: Milestone?, saving: Boolean, onSave: (MilestoneInput) -> Unit, onDismiss: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(milestone?.title.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(milestone?.description.orEmpty()) }
    var dueOn by rememberSaveable(stateSaver = DaySaver) { mutableStateOf(milestone?.dueOn) }
    var pickingDate by remember { mutableStateOf(false) }
    BottomSheet(onDismiss, title = if (milestone == null) "New milestone" else "Edit milestone") {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(20.dp)) {
            FormField("Title", required = true) { TextInput(title, { title = it }, placeholder = "Title") }
            FormField("Due date (optional)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(dueOn?.let(::formatDay) ?: "Choose a date", { pickingDate = !pickingDate }, leadingIcon = Octicons.Calendar16)
                    if (dueOn != null) Button("Clear", { dueOn = null }, variant = ButtonVariant.Invisible)
                }
            }
            if (pickingDate) {
                CalendarMonth(dueOn, onSelect = {
                    dueOn = it
                    pickingDate = false
                })
            }
            FormField("Description") { TextInput(description, { description = it }, minLines = 4) }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
                Button("Cancel", onDismiss)
                Button(
                    text = if (milestone == null) "Create milestone" else "Save changes",
                    onClick = { onSave(MilestoneInput(title.trim(), description.trim(), dueOn)) },
                    variant = ButtonVariant.Primary,
                    enabled = title.isNotBlank(),
                    loading = saving,
                )
            }
        }
    }
}
