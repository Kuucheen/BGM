package io.github.kuucheen.bettergithub.feature.repo.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.BorderBox
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoOverviewQuery

/** Shown in place of the files while a repository has none. */
@Composable
internal fun SetupGuide(repository: RepoOverviewQuery.Repository, canWrite: Boolean) {
    if (!canWrite) {
        Blankslate("This repository is empty.", icon = Octicons.Repo24)
        return
    }
    val navigator = LocalNavigator.current
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp), Arrangement.spacedBy(16.dp)) {
        SetupStep("Quick setup") {
            CloneAddress(repository)
            Text(
                "Get started by creating a new file. We recommend every repository include a README, LICENSE, and .gitignore.",
                color = PrimerTheme.colors.foreground.muted,
            )
            Button(
                "Create a new file",
                { navigator.navigate(Route.EditFile(repository.id(), ref = null, path = "", isNew = true)) },
                variant = ButtonVariant.Primary,
                leadingIcon = Octicons.FileAdded16,
            )
        }
        SetupStep("Create a new repository on the command line") { CopyField(createCommands(repository.name, repository.sshUrl)) }
        SetupStep("Push an existing repository from the command line") { CopyField(pushCommands(repository.sshUrl)) }
    }
}

@Composable
private fun SetupStep(title: String, content: @Composable () -> Unit) {
    BorderBox(header = { Text(title) }) { Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) { content() } }
}

internal fun createCommands(name: String, remote: String) = """
    echo "# $name" >> README.md
    git init
    git add README.md
    git commit -m "first commit"
    git branch -M main
    git remote add origin $remote
    git push -u origin main
""".trimIndent()

internal fun pushCommands(remote: String) = """
    git remote add origin $remote
    git branch -M main
    git push -u origin main
""".trimIndent()
