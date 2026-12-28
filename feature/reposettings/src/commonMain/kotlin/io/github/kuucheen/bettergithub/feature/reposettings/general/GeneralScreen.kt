package io.github.kuucheen.bettergithub.feature.reposettings.general

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BranchName
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.TopicTag
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.IssueCreationPolicy
import io.github.kuucheen.bettergithub.core.network.graphql.type.PullRequestCreationPolicy
import io.github.kuucheen.bettergithub.core.network.graphql.type.RepositoryVisibility
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.feature.reposettings.BranchPicker
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.Choice
import io.github.kuucheen.bettergithub.feature.reposettings.ChoiceRow
import io.github.kuucheen.bettergithub.feature.reposettings.PromptDialog
import io.github.kuucheen.bettergithub.feature.reposettings.RiskyChange
import io.github.kuucheen.bettergithub.feature.reposettings.RiskyChangeDialog
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsColumn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import io.github.kuucheen.bettergithub.feature.reposettings.ValueRow
import io.github.kuucheen.bettergithub.feature.reposettings.WebsiteRow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun GeneralScreen(repo: RepoId, model: GeneralModel = koinViewModel { parametersOf(repo) }) {
    val navigator = LocalNavigator.current
    val gone by model.gone.collectAsStateWithLifecycle()
    LaunchedEffect(gone) {
        when (val reason = gone) {
            is RepoGone.Renamed -> navigator.replace(SettingsSection.General.route(reason.repo))
            RepoGone.Deleted -> {
                navigator.closeRepo(repo)
                navigator.navigate(Route.User(repo.owner))
            }
            null -> Unit
        }
    }
    SettingsPage("General", repo, "", model) {
        LoadContent(model.settings, placeholder = { CardsPlaceholder() }) { settings ->
            SettingsColumn {
                if (settings.isArchived) {
                    Banner("This repository is archived, so most of its settings are read-only. Unarchive it to change them.", variant = BannerVariant.Warning)
                }
                AboutCard(repo, settings, model)
                DefaultBranchCard(repo, settings, model)
                FeaturesCard(settings, model)
                PullRequestsCard(settings, model)
                ReleasesCard(model)
                SocialPreviewCard(repo, settings)
                WebsiteOnlyCard(repo)
                DangerZone(repo, settings, model)
            }
        }
    }
}

private enum class AboutDialog { Name, Description, Website, Topics }

@Composable
private fun AboutCard(repo: RepoId, settings: GeneralSettings, model: GeneralModel) {
    var dialog by rememberSaveable { mutableStateOf<AboutDialog?>(null) }
    // What was typed last, so that it isn't lost when GitHub can't be reached.
    var lastDescription by rememberSaveable { mutableStateOf<String?>(null) }
    var risky by remember { mutableStateOf<RiskyChange?>(null) }
    val editable = !settings.isArchived
    RiskyChangeDialog(risky) { risky = null }
    SettingsCard("General") {
        row { ValueRow("Repository name", settings.name, { dialog = AboutDialog.Name }, enabled = editable) }
        row { ValueRow("Description", settings.description.ifEmpty { null }, { dialog = AboutDialog.Description }, enabled = editable) }
        row { ValueRow("Website", settings.website.ifEmpty { null }, { dialog = AboutDialog.Website }, enabled = editable) }
        row { TopicsRow(settings.topics, editable) { dialog = AboutDialog.Topics } }
        row {
            SwitchRow(
                "Template repository", settings.isTemplate, model::setTemplate, enabled = editable,
                description = "Template repositories let users generate new repositories with the same directory structure and files.",
            )
        }
        row {
            SwitchRow(
                "Require contributors to sign off on web-based commits", settings.requiresSignoff, model::setSignoff, enabled = editable,
                description = "Contributors agree to the repository's terms each time they commit through GitHub's web interface.",
            )
        }
        if (settings.isInOrganization && settings.visibility != RepositoryVisibility.PUBLIC) {
            row {
                SwitchRow(
                    "Allow forking", settings.allowsForking,
                    { on ->
                        if (on) {
                            risky = RiskyChange(
                                "Allow forking", "Everybody with access will be able to copy this repository to their own account.", "Allow forking",
                            ) { model.setForking(true) }
                        } else {
                            model.setForking(false)
                        }
                    },
                    enabled = editable,
                )
            }
        }
    }
    val close = { dialog = null }
    when (dialog) {
        AboutDialog.Name -> PromptDialog(
            "Rename repository", "Repository name", "Rename", model::rename, close, settings.name,
            hint = "Links to $repo will be redirected to the new name.",
            isValid = { name -> name.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "-_." } },
        )
        AboutDialog.Description -> PromptDialog(
            "Edit description", "Description", "Save changes",
            {
                lastDescription = it
                model.setDescription(settings.description, it)
            },
            close, settings.description,
            minLines = 3, allowEmpty = true, start = lastDescription ?: settings.description, isValid = { it.length <= 350 },
            hint = "At most 350 characters.",
        )
        AboutDialog.Website -> PromptDialog(
            "Edit website", "Website", "Save changes", { model.setWebsite(settings.website, it) }, close, settings.website,
            allowEmpty = true, placeholder = "https://",
        )
        AboutDialog.Topics -> TopicsSheet(settings.topics, { model.setTopics(settings.topics, it) }, close)
        null -> Unit
    }
}

@Composable
private fun TopicsRow(topics: List<String>, enabled: Boolean, onEdit: () -> Unit) {
    if (topics.isEmpty()) {
        ValueRow("Topics", null, onEdit, enabled = enabled)
    } else {
        ActionListItem(
            onClick = onEdit,
            enabled = enabled,
            trailing = { Octicon(Octicons.Pencil16, null, tint = PrimerTheme.colors.foreground.muted) },
        ) {
            Text("Topics")
            FlowRow(Modifier.padding(top = 8.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) {
                topics.forEach { TopicTag(it, onEdit) }
            }
        }
    }
}

@Composable
private fun DefaultBranchCard(repo: RepoId, settings: GeneralSettings, model: GeneralModel) {
    val branch = settings.defaultBranch ?: return
    var picking by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var newDefault by rememberSaveable { mutableStateOf<String?>(null) }
    SettingsCard(
        "Default branch",
        "The base of your repository, against which all pull requests and code commits are automatically made.",
    ) {
        row {
            ActionListItem(
                onClick = { picking = true },
                enabled = !settings.isArchived,
                trailing = { Octicon(Octicons.ArrowSwitch16, null, tint = PrimerTheme.colors.foreground.muted) },
            ) { BranchName(branch) }
        }
        row { ActionListItem("Rename branch", icon = Octicons.Pencil16, enabled = !settings.isArchived, onClick = { renaming = true }) }
    }
    if (picking) BranchPicker(repo, "Switch default branch", branch, { if (it != branch) newDefault = it }, { picking = false })
    newDefault?.let { target ->
        ConfirmDialog(
            "Update default branch",
            "Changing the default branch to $target can have unintended consequences for new pull requests and clones.",
            "Update", { model.setDefaultBranch(branch, target) }, { newDefault = null }, danger = true,
        )
    }
    if (renaming) {
        PromptDialog(
            "Rename this branch", "Rename $branch to", "Rename branch", { model.renameDefaultBranch(branch, it) }, { renaming = false }, branch,
            hint = "Open pull requests and branch protection rules move to the new name. Your members will have to update their local copies.",
        )
    }
}

@Composable
private fun FeaturesCard(settings: GeneralSettings, model: GeneralModel) {
    val editable = !settings.isArchived
    SettingsCard("Features") {
        row { SwitchRow("Wikis", settings.hasWiki, model::setWiki, description = "Host documentation for your repository.", enabled = editable) }
        row { SwitchRow("Issues", settings.hasIssues, model::setIssues, description = "Track your work and collect feedback.", enabled = editable) }
        if (settings.hasIssues && settings.issuePolicy != null) {
            row {
                ChoiceRow(
                    "Who can open issues",
                    listOf(Choice(IssueCreationPolicy.ALL, "All users"), Choice(IssueCreationPolicy.COLLABORATORS_ONLY, "Collaborators only")),
                    settings.issuePolicy, { model.setIssuePolicy(settings.id, settings.issuePolicy, it) }, editable,
                )
            }
        }
        row {
            SwitchRow(
                "Sponsorships", settings.hasSponsorships, { model.setSponsorships(settings.id, it) }, enabled = editable,
                description = "Show a “Sponsor” button with the links from your FUNDING.yml file.",
            )
        }
        row {
            SwitchRow(
                "Discussions", settings.hasDiscussions, { model.setDiscussions(settings.id, it) }, enabled = editable,
                description = "A space for your community to ask questions and share ideas.",
            )
        }
        row {
            SwitchRow(
                "Projects", settings.hasProjects, model::setProjects, enabled = editable,
                description = "Plan and track work. Turning this off only hides the tab here.",
            )
        }
        row { SwitchRow("Pull requests", settings.hasPullRequests, model::setPullRequests, description = "Accept changes from others.", enabled = editable) }
        if (settings.hasPullRequests && settings.pullPolicy != null) {
            row {
                ChoiceRow(
                    "Who can create pull requests",
                    listOf(
                        Choice(PullRequestCreationPolicy.ALL, "All users"),
                        Choice(PullRequestCreationPolicy.COLLABORATORS_ONLY, "Collaborators only"),
                    ),
                    settings.pullPolicy, { model.setPullPolicy(settings.pullPolicy, it) }, editable,
                )
            }
        }
    }
}

@Composable
private fun PullRequestsCard(settings: GeneralSettings, model: GeneralModel) {
    if (!settings.hasPullRequests) return
    val editable = !settings.isArchived
    SettingsCard("Pull requests", "How pull requests can be merged. At least one option has to be selected.") {
        row {
            SwitchRow(
                "Allow merge commits", settings.mergeCommit, model::setMergeCommit, enabled = editable,
                description = "Add all commits from the head branch to the base branch with a merge commit.",
            )
        }
        if (settings.mergeCommit) {
            row {
                ChoiceRow(
                    "Default commit message", MergeMessage.entries.map { Choice(it, it.title) }, settings.mergeMessage,
                    { new -> if (new != null) model.setMergeMessage(settings.mergeMessage, new) }, editable,
                )
            }
        }
        row {
            SwitchRow(
                "Allow squash merging", settings.squash, model::setSquash, enabled = editable,
                description = "Combine all commits from the head branch into a single commit in the base branch.",
            )
        }
        if (settings.squash) {
            row {
                ChoiceRow(
                    "Default commit message", SquashMessage.entries.map { Choice(it, it.title) }, settings.squashMessage,
                    { new -> if (new != null) model.setSquashMessage(settings.squashMessage, new) }, editable,
                )
            }
        }
        row {
            SwitchRow(
                "Allow rebase merging", settings.rebase, model::setRebase, enabled = editable,
                description = "Add all commits from the head branch onto the base branch individually.",
            )
        }
        row {
            SwitchRow(
                "Always suggest updating pull request branches", settings.suggestsUpdating, model::setSuggestsUpdating, enabled = editable,
                description = "Offer to update the branch whenever the base branch has new changes.",
            )
        }
        row {
            SwitchRow(
                "Allow auto-merge", settings.autoMerge, model::setAutoMerge, enabled = editable,
                description = "Wait for merge requirements to be met and then merge automatically.",
            )
        }
        row {
            SwitchRow(
                "Automatically delete head branches", settings.deletesBranches, model::setDeletesBranches, enabled = editable,
                description = "Deleted branches can still be restored.",
            )
        }
    }
}

@Composable
private fun ReleasesCard(model: GeneralModel) {
    val state by model.immutableReleases.state.collectAsStateWithLifecycle()
    val releases = state.valueOrNull ?: return
    var risky by remember { mutableStateOf<RiskyChange?>(null) }
    RiskyChangeDialog(risky) { risky = null }
    SettingsCard("Releases") {
        row {
            SwitchRow(
                "Enable release immutability", releases.enabled,
                { on ->
                    if (on) {
                        model.setImmutableReleases(true)
                    } else {
                        risky = RiskyChange(
                            "Disable release immutability", "Assets and tags of releases published from now on can be replaced by anyone who may write.",
                            "Disable",
                        ) { model.setImmutableReleases(false) }
                    }
                },
                enabled = !releases.enforcedByOwner,
                description = if (releases.enforcedByOwner) {
                    "The owner of this repository requires immutable releases."
                } else {
                    "Disallow assets and tags from being modified once a release is published."
                },
            )
        }
    }
}

@Composable
private fun SocialPreviewCard(repo: RepoId, settings: GeneralSettings) {
    SettingsCard("Social preview", "The image that is shown when somebody shares a link to your repository.") {
        if (settings.customPreviewImage != null) {
            row {
                AsyncImage(
                    settings.customPreviewImage, "Social preview image",
                    Modifier.padding(16.dp).fillMaxWidth().aspectRatio(2f).clip(PrimerShape).border(1.dp, PrimerTheme.colors.border.default, PrimerShape),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        row {
            WebsiteRow(
                if (settings.customPreviewImage == null) "Upload an image on github.com" else "Change the image on github.com", repo,
                description = if (settings.customPreviewImage == null) "Currently GitHub draws one for you." else null,
            )
        }
    }
}

@Composable
private fun WebsiteOnlyCard(repo: RepoId) {
    SettingsCard("More on github.com", "GitHub has no interface for apps to change these.") {
        row { WebsiteRow("Limit branches and tags per push", repo) }
        row { WebsiteRow("Include Git LFS objects in archives", repo) }
        row { WebsiteRow("Auto-close issues with merged linked pull requests", repo) }
        row { WebsiteRow("Preserve this repository", repo, description = "GitHub Arctic Code Vault") }
    }
}
