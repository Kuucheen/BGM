package io.github.kuucheen.bettergithub.feature.projects.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SkeletonList
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.GitHubException
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.feature.projects.graphql.ProjectWorkflowsQuery
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import kotlinx.datetime.number
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Immutable
data class Workflow(val id: String, val number: Int, val name: String, val isEnabled: Boolean)

class WorkflowsModel(projectId: String, github: GitHubClient) : ScreenModel() {
    val workflows: Loader<List<Workflow>> = freshLoader {
        val project = github.query(ProjectWorkflowsQuery(projectId)).node?.onProjectV2 ?: throw GitHubException.NotFound()
        project.workflows.nodes.orEmpty().mapNotNull { it?.run { Workflow(id, number, name, enabled) } }.sortedByDescending { it.isEnabled }
    }
}

/** GitHub only lets apps list the workflows of a project, so they are changed on the website. */
@Composable
internal fun WorkflowsPage(
    project: Project,
    onClose: () -> Unit,
    model: WorkflowsModel = koinViewModel(key = "workflows-${project.id}") { parametersOf(project.id) },
) {
    val navigator = LocalNavigator.current
    val edit = { path: String -> navigator.openInBrowser("${project.summary.url}/workflows$path") }
    ShowMessages(model)
    Column(Modifier.fillMaxSize()) {
        TopBar("Workflows", subtitle = project.summary.title, onBack = onClose) {
            if (project.canUpdate) IconButton(Octicons.LinkExternal16, "Edit on github.com", { edit("") }, iconSize = 16.dp)
        }
        LoadContent(model.workflows, placeholder = { SkeletonList(avatar = false) }) { workflows ->
            LazyColumn(Modifier.fillMaxSize()) {
                if (workflows.isEmpty()) {
                    item {
                        Blankslate(
                            "No workflows",
                            description = "Workflows add, change and archive items by themselves.",
                            icon = Octicons.Workflow24,
                        )
                    }
                }
                items(workflows, key = { it.id }) { workflow ->
                    ActionListItem(
                        workflow.name,
                        icon = Octicons.Workflow16,
                        iconTint = if (workflow.isEnabled) PrimerTheme.colors.foreground.success else null,
                        description = if (project.canUpdate) "Edit on github.com" else null,
                        onClick = if (project.canUpdate) ({ edit("/${workflow.number}") }) else null,
                        trailing = { Label(
                            if (workflow.isEnabled) "On" else "Off",
                            variant = if (workflow.isEnabled) LabelVariant.Success else LabelVariant.Muted,
                        ) },
                    )
                    Divider()
                }
            }
        }
    }
}
