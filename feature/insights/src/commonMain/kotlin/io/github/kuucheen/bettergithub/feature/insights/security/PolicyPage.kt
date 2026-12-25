package io.github.kuucheen.bettergithub.feature.insights.security

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.markup.GitHubHtml
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The SECURITY.md of the repository or its owner. */
@Composable
internal fun PolicyPage(repo: RepoId, canWrite: Boolean, model: SecurityModel) {
    LoadContent(model.overview) { overview ->
        if (overview.policy == null) MissingPolicy(repo, overview.branch, canWrite) else Policy(overview.policy)
    }
}

@Composable
private fun Policy(file: PolicyFile, model: PolicyModel = koinViewModel(key = "policy:$file") { parametersOf(file) }) {
    ShowMessages(model)
    LoadContent(model.html) { html ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            GitHubHtml(html, Modifier.padding(16.dp), file.repo, path = file.path.substringBeforeLast('/', ""))
        }
    }
}

@Composable
private fun MissingPolicy(repo: RepoId, branch: String?, canWrite: Boolean) {
    val navigator = LocalNavigator.current
    Blankslate(
        "No security policy",
        description = "$repo doesn't say yet how to report a vulnerability.",
        icon = Octicons.Law24,
        action = if (canWrite && branch != null) {
            {
                val file = Route.EditFile(repo, branch, "SECURITY.md", isNew = true)
                Button("Start setup", { navigator.navigate(file) }, variant = ButtonVariant.Primary)
            }
        } else {
            null
        },
    )
}
