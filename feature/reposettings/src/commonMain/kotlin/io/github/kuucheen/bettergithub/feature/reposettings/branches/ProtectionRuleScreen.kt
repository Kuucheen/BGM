package io.github.kuucheen.bettergithub.feature.reposettings.branches

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.feature.reposettings.Actor
import io.github.kuucheen.bettergithub.feature.reposettings.ActorPicker
import io.github.kuucheen.bettergithub.feature.reposettings.ActorScope
import io.github.kuucheen.bettergithub.feature.reposettings.CardScope
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.Choice
import io.github.kuucheen.bettergithub.feature.reposettings.ChoiceRow
import io.github.kuucheen.bettergithub.feature.reposettings.CloseWhenDone
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsForm
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import io.github.kuucheen.bettergithub.feature.reposettings.actors
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private typealias Edit = (ProtectionRule.() -> ProtectionRule) -> Unit

/** All options of a branch protection rule. [ruleId] is null for a new one. */
@Composable
fun ProtectionRuleScreen(repo: RepoId, ruleId: String?, model: ProtectionRuleModel = koinViewModel { parametersOf(repo, ruleId) }) {
    val running by model.running.collectAsStateWithLifecycle()
    val hasTeams = rememberIsInOrganization(repo)
    var deleting by remember { mutableStateOf(false) }
    val menu = if (ruleId == null) emptyList() else listOf(MenuItem("Delete rule", Octicons.Trash16, danger = true) { deleting = true })
    CloseWhenDone(model)
    SettingsPage("Branch protection rule", repo, SettingsSection.Branches.path, model, menu) {
        LoadContent(model.form, Modifier.weight(1f), placeholder = { CardsPlaceholder() }) { form ->
            val rule = form.draft
            Column {
                SettingsForm(
                    submitText = if (ruleId == null) "Create" else "Save changes",
                    onSubmit = { model.save(rule) },
                    canSubmit = form.isChanged && rule.problem == null,
                    submitting = ProtectionRuleModel.SAVE in running,
                ) {
                    val problem = rule.problem
                    if (problem != null && form.isChanged || !rule.isComplete) Banner(problem.orEmpty(), variant = BannerVariant.Warning)
                    FormField("Branch name pattern", required = true, hint = "Use * for any characters, as in release/*") {
                        TextInput(rule.pattern, { text -> model.edit { copy(pattern = text) } }, placeholder = "main", monospace = true)
                    }
                    SettingsCard("Protect matching branches") {
                        pullRequestOptions(rule, hasTeams, repo, model::edit)
                        checkOptions(rule, repo, model::edit)
                        otherRequirements(rule, repo, model::edit)
                        if (hasTeams) pushOptions(rule, repo, model::edit)
                    }
                    SettingsCard("Rules applied to everyone including administrators") { exceptions(rule, hasTeams, repo, model::edit) }
                }
            }
        }
    }
    if (deleting) {
        ConfirmDialog(
            "Delete branch protection rule", "Matching branches will no longer be protected by this rule.", "Delete",
            model::delete, { deleting = false }, danger = true,
        )
    }
}

private fun CardScope.pullRequestOptions(rule: ProtectionRule, hasTeams: Boolean, repo: RepoId, edit: Edit) {
    switch(
        "Require a pull request before merging", rule.requiresPullRequest,
        "All commits must be made to a non-protected branch and submitted via a pull request before they can be merged.",
    ) { edit { copy(requiresPullRequest = it) } }
    if (!rule.requiresPullRequest) return
    row {
        ChoiceRow(
            "Required number of approvals", (0..MAX_APPROVALS).map { Choice(it, if (it == 0) "None" else "$it") }, rule.approvals,
            { edit { copy(approvals = it) } }, modifier = NestedRow,
        )
    }
    nested("Dismiss stale pull request approvals when new commits are pushed", rule.dismissesStaleReviews) {
        edit { copy(dismissesStaleReviews = it) }
    }
    nested("Require review from Code Owners", rule.requiresCodeOwners) { edit { copy(requiresCodeOwners = it) } }
    nested("Require approval of the most recent reviewable push", rule.requiresLastPushApproval) {
        edit { copy(requiresLastPushApproval = it) }
    }
    if (!hasTeams) return
    nested("Restrict who can dismiss pull request reviews", rule.restrictsDismissals) { edit { copy(restrictsDismissals = it) } }
    if (rule.restrictsDismissals) people(repo, "Who can dismiss reviews", rule.dismissers) { edit { copy(dismissers = it) } }
    row { ActionListItem("Allow specified actors to bypass required pull requests", NestedRow) }
    people(repo, "Who can bypass pull requests", rule.pullRequestBypassers) { edit { copy(pullRequestBypassers = it) } }
}

private fun CardScope.checkOptions(rule: ProtectionRule, repo: RepoId, edit: Edit) {
    switch(
        "Require status checks to pass before merging", rule.requiresChecks,
        "Commits must first be pushed to another branch, then merged or pushed directly to a matching branch after checks have passed.",
    ) { edit { copy(requiresChecks = it) } }
    if (!rule.requiresChecks) return
    nested("Require branches to be up to date before merging", rule.requiresUpToDate) { edit { copy(requiresUpToDate = it) } }
    statusChecks(rule.checks, { edit { copy(checks = it) } }, repo)
}

private fun CardScope.otherRequirements(rule: ProtectionRule, repo: RepoId, edit: Edit) {
    switch("Require conversation resolution before merging", rule.requiresResolution, "All conversations on code must be resolved.") {
        edit { copy(requiresResolution = it) }
    }
    switch("Require signed commits", rule.requiresSignatures, "Commits pushed to matching branches must have verified signatures.") {
        edit { copy(requiresSignatures = it) }
    }
    switch("Require linear history", rule.requiresLinearHistory, "Prevent merge commits from being pushed to matching branches.") {
        edit { copy(requiresLinearHistory = it) }
    }
    switch(
        "Require deployments to succeed before merging", rule.requiresDeployments,
        "Choose which environments must be successfully deployed to before branches can be merged.",
    ) { edit { copy(requiresDeployments = it) } }
    if (rule.requiresDeployments) row { EnvironmentsRow(repo, rule.environments, { edit { copy(environments = it) } }) }
    switch("Lock branch", rule.isLocked, "Branch is read-only. Users cannot push to the branch.") { edit { copy(isLocked = it) } }
    if (rule.isLocked) nested("Allow fork syncing", rule.allowsForkSyncing) { edit { copy(allowsForkSyncing = it) } }
    switch(
        "Do not allow bypassing the above settings", rule.includesAdmins,
        "The above settings will apply to administrators and custom roles with the bypass permission.",
    ) { edit { copy(includesAdmins = it) } }
}

private fun CardScope.pushOptions(rule: ProtectionRule, repo: RepoId, edit: Edit) {
    switch(
        "Restrict who can push to matching branches", rule.restrictsPushes,
        "Only people, teams, or apps allowed to push will be able to create new branches matching this rule.",
    ) { edit { copy(restrictsPushes = it) } }
    if (!rule.restrictsPushes) return
    nested("Restrict pushes that create matching branches", rule.blocksCreations) { edit { copy(blocksCreations = it) } }
    people(repo, "Who can push", rule.pushers) { edit { copy(pushers = it) } }
}

private fun CardScope.exceptions(rule: ProtectionRule, hasTeams: Boolean, repo: RepoId, edit: Edit) {
    row {
        // Only organizations can name who may force push.
        val options = ForcePushers.entries.filter { hasTeams || it != ForcePushers.Specific || rule.forcePushers == it }
        ChoiceRow("Allow force pushes", options.map { Choice(it, it.title) }, rule.forcePushers, { edit { copy(forcePushers = it) } })
    }
    if (rule.forcePushers == ForcePushers.Specific) people(repo, "Who can force push", rule.namedForcePushers) {
        edit { copy(namedForcePushers = it) }
    }
    switch("Allow deletions", rule.allowsDeletions, "Allow users with push access to delete matching branches.") {
        edit { copy(allowsDeletions = it) }
    }
}

private fun CardScope.switch(text: String, checked: Boolean, description: String, onChange: (Boolean) -> Unit) =
    row { SwitchRow(text, checked, onChange, description = description) }

private fun CardScope.nested(
    text: String, checked: Boolean, onChange: (Boolean) -> Unit,
) = row { SwitchRow(text, checked, onChange, NestedRow) }

private fun CardScope.people(repo: RepoId, title: String, people: List<Actor>, onChange: (List<Actor>) -> Unit) = row {
    var picking by remember { mutableStateOf(false) }
    Column(NestedRow) {
        CardScope().apply { actors(people, "Add people or teams", { picking = true }, { onChange(people - it) }) }.rows.forEach { it() }
    }
    if (picking) ActorPicker(repo, title, ActorScope.RepositoryMembers, people, { onChange(people + it) }, { picking = false })
}

private const val MAX_APPROVALS = 6
