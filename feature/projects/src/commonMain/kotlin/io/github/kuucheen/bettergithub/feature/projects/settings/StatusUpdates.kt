package io.github.kuucheen.bettergithub.feature.projects.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apollographql.apollo.api.Optional
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.conversation.ActorUi
import io.github.kuucheen.bettergithub.core.conversation.toUi
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.markup.MarkdownEditor
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.network.Page
import io.github.kuucheen.bettergithub.core.network.graphql.type.CreateProjectV2StatusUpdateInput
import io.github.kuucheen.bettergithub.core.network.graphql.type.UpdateProjectV2StatusUpdateInput
import io.github.kuucheen.bettergithub.core.ui.IconText
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.projects.api.ISO_DATE_LENGTH
import io.github.kuucheen.bettergithub.feature.projects.graphql.CreateStatusUpdateMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.DeleteStatusUpdateMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.ProjectStatusUpdatesQuery
import io.github.kuucheen.bettergithub.feature.projects.graphql.UpdateStatusUpdateMutation
import io.github.kuucheen.bettergithub.feature.projects.graphql.fragment.StatusUpdateFields
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.ProjectStatus
import io.github.kuucheen.bettergithub.feature.projects.model.formatDay
import io.github.kuucheen.bettergithub.feature.projects.model.status
import io.github.kuucheen.bettergithub.feature.projects.shared.DateSheet
import io.github.kuucheen.bettergithub.feature.projects.shared.FormPage
import io.github.kuucheen.bettergithub.feature.projects.shared.ProjectStatusLabel
import io.github.kuucheen.bettergithub.feature.projects.shared.icon
import io.github.kuucheen.bettergithub.feature.projects.shared.projectStatuses
import io.github.kuucheen.bettergithub.feature.projects.shared.title
import kotlin.time.Instant
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Immutable
data class StatusUpdate(
    val id: String,
    val status: ProjectStatus?,
    val body: String,
    val bodyHtml: String,
    val startDate: LocalDate?,
    val targetDate: LocalDate?,
    val createdAt: Instant,
    val author: ActorUi?,
)

/** What the form for a status update asks for. */
data class StatusInput(val status: ProjectStatus?, val body: String, val startDate: LocalDate?, val targetDate: LocalDate?)

class StatusUpdatesModel(private val projectId: String, private val github: GitHubClient) : ScreenModel() {
    val updates: Pager<StatusUpdate> = pager(StatusUpdate::id) { cursor ->
        val page = github.query(
            ProjectStatusUpdatesQuery(projectId, cursor),
        ).node?.onProjectV2?.statusUpdates ?: throw GitHubException.NotFound()
        Page(
            page.nodes.orEmpty().mapNotNull { it?.statusUpdateFields?.toUpdate() },
            page.pageInfo.endCursor.takeIf { page.pageInfo.hasNextPage },
            page.totalCount,
        )
    }

    /** Creates an update, or changes the one with the id [id]. */
    fun save(id: String?, input: StatusInput, onDone: () -> Unit) {
        action(SAVE) {
            val body = Optional.present(input.body)
            val status = Optional.present(input.status)
            val start = Optional.present(input.startDate?.toString())
            val target = Optional.present(input.targetDate?.toString())
            val saved = if (id == null) {
                val new = CreateProjectV2StatusUpdateInput(
                    body = body, projectId = projectId, startDate = start, status = status, targetDate = target,
                )
                github.mutate(CreateStatusUpdateMutation(new)).createProjectV2StatusUpdate?.statusUpdate?.statusUpdateFields
            } else {
                val change = UpdateProjectV2StatusUpdateInput(
                    body = body, startDate = start, status = status, statusUpdateId = id, targetDate = target,
                )
                github.mutate(UpdateStatusUpdateMutation(change)).updateProjectV2StatusUpdate?.statusUpdate?.statusUpdateFields
            }?.toUpdate() ?: throw GitHubException.Unexpected("GitHub didn't return the status update.")
            updates.update { list -> if (id == null) listOf(saved) + list else list.map { if (it.id == id) saved else it } }
            onDone()
        }
    }

    fun delete(update: StatusUpdate, onDone: () -> Unit) {
        val before = updates.state.value.items
        updates.update { it - update }
        action("delete-${update.id}", onError = { updates.update { before } }) {
            github.mutate(DeleteStatusUpdateMutation(update.id))
            onDone()
        }
    }

    companion object {
        const val SAVE = "save"
    }
}

private fun StatusUpdateFields.toUpdate() = StatusUpdate(
    id = id,
    status = status,
    body = body.orEmpty(),
    bodyHtml = bodyHTML.orEmpty(),
    startDate = startDate?.let { LocalDate.parse(it.take(ISO_DATE_LENGTH)) },
    targetDate = targetDate?.let { LocalDate.parse(it.take(ISO_DATE_LENGTH)) },
    createdAt = createdAt,
    author = creator?.actorFields?.toUi(),
)

@Composable
internal fun StatusUpdatesPage(
    project: Project,
    onChanged: () -> Unit,
    onClose: () -> Unit,
    model: StatusUpdatesModel = koinViewModel(key = "updates-${project.id}") { parametersOf(project.id) },
) {
    var writing by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<StatusUpdate?>(null) }
    var deleting by remember { mutableStateOf<StatusUpdate?>(null) }
    ShowMessages(model)
    if (writing || editing != null) {
        val close = {
            writing = false
            editing = null
        }
        val running by model.running.collectAsStateWithLifecycle()
        return StatusForm(editing, StatusUpdatesModel.SAVE in running, close) { input ->
            model.save(editing?.id, input) {
                close()
                onChanged()
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("Status updates", subtitle = project.summary.title, onBack = onClose) {
            if (project.canUpdate) IconButton(Octicons.Plus24, "Add update", { writing = true })
        }
        PagedList(
            model.updates,
            { it.id },
            empty = {
                Blankslate("No status updates", description = "Tell everybody whether this project is on track.", icon = Octicons.Pulse24)
            },
        ) { update -> UpdateRow(update, project.canUpdate, { editing = update }, { deleting = update }) }
    }
    deleting?.let { update ->
        ConfirmDialog(
            "Delete status update?", "This can't be undone.", "Delete", { model.delete(
                update, onChanged,
            ) }, { deleting = null }, danger = true,
        )
    }
}

@Composable
private fun UpdateRow(update: StatusUpdate, canUpdate: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Avatar(update.author?.avatarUrl, null, size = 24.dp)
            Text(
                "${update.author?.login ?: "ghost"} · ${update.createdAt.relativeTime()}",
                Modifier.weight(1f),
                style = PrimerTheme.typography.bodySmall,
                color = PrimerTheme.colors.foreground.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (canUpdate) {
                val menu = listOf(
                    MenuItem("Edit", Octicons.Pencil16, onClick = onEdit),
                    MenuItem("Delete", Octicons.Trash16, danger = true, onClick = onDelete),
                )
                ActionMenu(menu) { open -> KebabButton(open) }
            }
        }
        update.status?.let { ProjectStatusLabel(it) }
        val dates = listOfNotNull(
            update.startDate?.let { "Start: ${formatDay(it)}" },
            update.targetDate?.let { "Target: ${formatDay(it)}" },
        )
        if (dates.isNotEmpty()) IconText(dates.joinToString("   "), Octicons.Calendar16)
        if (update.bodyHtml.isNotBlank()) GitHubHtml(update.bodyHtml, Modifier.fillMaxWidth().padding(end = 12.dp), compact = true)
    }
}

@Composable
private fun StatusForm(update: StatusUpdate?, saving: Boolean, onClose: () -> Unit, onSave: (StatusInput) -> Unit) {
    var status by rememberSaveable { mutableStateOf(update?.status ?: ProjectStatus.ON_TRACK) }
    var body by rememberSaveable { mutableStateOf(update?.body.orEmpty()) }
    var start by remember { mutableStateOf(update?.startDate) }
    var target by remember { mutableStateOf(update?.targetDate) }
    FormPage(
        if (update == null) "Add update" else "Edit update",
        "Save",
        { onSave(StatusInput(status, body, start, target)) },
        onClose,
        submitting = saving,
    ) {
        FormField("Status") {
            BorderBox {
                projectStatuses.forEach { entry ->
                    ActionListItem(entry.title, icon = entry.icon, selected = entry == status, onClick = { status = entry })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FormField("Start date", Modifier.weight(1f)) { DateButton("Start date", start) { start = it } }
            FormField("Target date", Modifier.weight(1f)) { DateButton("Target date", target) { target = it } }
        }
        FormField("Update") { MarkdownEditor(body, { body = it }, placeholder = "This project is moving along", minLines = 6) }
    }
}

@Composable
internal fun DateButton(title: String, date: LocalDate?, onChange: (LocalDate?) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    Button(date?.let { formatDay(it) } ?: "Choose…", { choosing = true }, Modifier.fillMaxWidth(), leadingIcon = Octicons.Calendar16)
    if (choosing) DateSheet(title, date, onChange) { choosing = false }
}
