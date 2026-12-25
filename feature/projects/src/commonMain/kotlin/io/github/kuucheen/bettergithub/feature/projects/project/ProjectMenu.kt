package io.github.kuucheen.bettergithub.feature.projects.project

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.feature.projects.model.Project
import io.github.kuucheen.bettergithub.feature.projects.model.ViewLayout
import io.github.kuucheen.bettergithub.feature.projects.shared.title
import io.github.kuucheen.bettergithub.feature.projects.shared.viewLayouts

@Composable
internal fun ProjectMenu(route: Route.Project, project: Project?, model: ProjectModel, onPage: (ProjectPage) -> Unit) {
    val navigator = LocalNavigator.current
    var namingView by remember { mutableStateOf(false) }
    val url = project?.summary?.url ?: navigator.webUrl(route)
    val pages = if (project == null) {
        emptyList()
    } else {
        listOfNotNull(
            MenuItem("About this project", Octicons.Book16) { onPage(ProjectPage.About) },
            MenuItem("Status updates", Octicons.Pulse16) { onPage(ProjectPage.Updates) },
            MenuItem("New view", Octicons.Plus16, startsGroup = true) { namingView = true }.takeIf { project.canUpdate },
            MenuItem("Archived items", Octicons.Archive16) { onPage(ProjectPage.Archive) },
            MenuItem("Workflows", Octicons.Workflow16) { onPage(ProjectPage.Workflows) },
            MenuItem("Settings", Octicons.Gear16) { onPage(ProjectPage.Settings) }.takeIf { project.canUpdate },
            MenuItem("Insights on github.com", Octicons.Graph16) { navigator.openInBrowser("${project.summary.url}/insights") },
        )
    }
    val common = if (url == null) {
        emptyList()
    } else {
        listOf(
            MenuItem("Share", Octicons.ShareAndroid16, startsGroup = pages.isNotEmpty()) { navigator.share(url) },
            MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(url) },
        )
    }
    ActionMenu(pages + common) { open -> KebabButton(open) }
    if (namingView) NewViewSheet(model::createView) { namingView = false }
}

@Composable
private fun NewViewSheet(onCreate: (String, ViewLayout) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var layout by rememberSaveable { mutableStateOf(0) }
    BottomSheet(onDismiss, "New view") {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
            FormField("Name", required = true) { TextInput(name, { name = it }, Modifier.fillMaxWidth()) }
            FormField("Layout") { SegmentedControl(viewLayouts.map { it.title }, layout, { layout = it }) }
            Button(
                "Create view",
                {
                    onCreate(name.trim(), viewLayouts[layout])
                    onDismiss()
                },
                Modifier.fillMaxWidth(),
                variant = ButtonVariant.Primary,
                enabled = name.isNotBlank(),
            )
        }
    }
}
