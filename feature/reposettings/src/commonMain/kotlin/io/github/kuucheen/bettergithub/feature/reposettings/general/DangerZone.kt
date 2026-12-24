package io.github.kuucheen.bettergithub.feature.reposettings.general

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryVisibility
import io.github.kuucheen.bettergithub.feature.reposettings.ExplainedAction
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard

private enum class DangerDialog { Visibility, Transfer, Archive, Delete }

@Composable
internal fun DangerZone(repo: RepoId, settings: GeneralSettings, model: GeneralModel) {
    var dialog by rememberSaveable { mutableStateOf<DangerDialog?>(null) }
    val running by model.running.collectAsStateWithLifecycle()
    val visibility = settings.visibility.rawValue.lowercase()
    SettingsCard("Danger Zone", danger = true) {
        if (!settings.isArchived) {
            row {
                ExplainedAction(
                    "Change repository visibility", "This repository is currently $visibility.",
                    if (settings.visibility == RepositoryVisibility.PUBLIC) "Change to private" else "Change to public",
                    { dialog = DangerDialog.Visibility },
                )
            }
            row {
                ExplainedAction(
                    "Transfer ownership",
                    "Transfer this repository to another user or to an organization where you have the ability to create repositories.",
                    "Transfer", { dialog = DangerDialog.Transfer }, running = GeneralModel.TRANSFER in running,
                )
            }
        }
        row {
            if (settings.isArchived) {
                ExplainedAction(
                    "Unarchive this repository", "Make issues, pull requests, labels, milestones, projects, wiki, releases, commits, tags, " +
                        "branches, reactions and comments writable again.",
                    "Unarchive this repository", { dialog = DangerDialog.Archive },
                )
            } else {
                ExplainedAction(
                    "Archive this repository", "Mark this repository as archived and read-only.",
                    "Archive this repository", { dialog = DangerDialog.Archive },
                )
            }
        }
        row {
            ExplainedAction(
                "Delete this repository", "Once you delete a repository, there is no going back. Please be certain.",
                "Delete this repository", { dialog = DangerDialog.Delete }, running = GeneralModel.DELETE in running,
            )
        }
    }
    val close = { dialog = null }
    when (dialog) {
        DangerDialog.Visibility -> VisibilityDialog(repo, settings.visibility, { model.setVisibility(settings.visibility, it) }, close)
        DangerDialog.Transfer -> TransferDialog(repo, model::transfer, close)
        DangerDialog.Archive -> ConfirmDialog(
            title = if (settings.isArchived) "Unarchive $repo" else "Archive $repo",
            text = if (settings.isArchived) {
                "This repository will no longer be read-only."
            } else {
                "This repository will become read-only: nobody can push, comment or open issues until it is unarchived. " +
                    "Before you archive, please consider updating its description and README."
            },
            confirmText = if (settings.isArchived) "Unarchive" else "Archive",
            onConfirm = { model.setArchived(!settings.isArchived) },
            onDismiss = close,
            danger = true,
            confirmationPhrase = "$repo",
        )
        DangerDialog.Delete -> ConfirmDialog(
            title = "Delete $repo",
            text = "This will permanently delete the $repo repository, wiki, issues, comments, packages, secrets, workflow runs, " +
                "and remove all collaborator associations.",
            confirmText = "Delete this repository",
            onConfirm = model::delete,
            onDismiss = close,
            danger = true,
            confirmationPhrase = "$repo",
        )
        null -> Unit
    }
}

@Composable
private fun VisibilityDialog(repo: RepoId, current: RepositoryVisibility, onChange: (RepositoryVisibility) -> Unit, onDismiss: () -> Unit) {
    val makePrivate = current == RepositoryVisibility.PUBLIC
    ConfirmDialog(
        title = if (makePrivate) "Make $repo private" else "Make $repo public",
        text = if (makePrivate) {
            "All stars and watchers will be lost permanently, forks will be detached from this repository, and published GitHub Pages sites " +
                "will be taken down unless your plan includes them for private repositories."
        } else {
            "The code will be visible to everyone who can visit GitHub, anyone can fork your repository, and all push rulesets will be disabled. " +
                "The history and logs of Actions will be visible to everyone too."
        },
        confirmText = if (makePrivate) "Make private" else "Make public",
        onConfirm = { onChange(if (makePrivate) RepositoryVisibility.PRIVATE else RepositoryVisibility.PUBLIC) },
        onDismiss = onDismiss,
        danger = true,
        confirmationPhrase = "$repo",
    )
}

@Composable
private fun TransferDialog(repo: RepoId, onTransfer: (newOwner: String, newName: String?) -> Unit, onDismiss: () -> Unit) {
    var owner by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(repo.name) }
    var typed by rememberSaveable { mutableStateOf("") }
    PrimerDialog(
        title = "Transfer $repo",
        onDismiss = onDismiss,
        buttons = {
            Button("Cancel", onDismiss)
            Button(
                "Transfer",
                {
                    onDismiss()
                    onTransfer(owner.trim(), name.trim().takeIf { it != repo.name && it.isNotEmpty() })
                },
                variant = ButtonVariant.Danger,
                enabled = owner.isNotBlank() && typed == "$repo",
            )
        },
    ) {
        Text("The new owner gets everything in this repository. If it is a person, they have to accept the transfer by email first.")
        FormField("New owner", required = true, hint = "The name of a user or organization") { TextInput(owner, { owner = it }) }
        FormField("Repository name") { TextInput(name, { name = it }) }
        FormField("To confirm, type \"$repo\" below") { TextInput(typed, { typed = it }) }
    }
}
