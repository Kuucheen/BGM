package io.github.kuucheen.bettergithub.feature.reposettings.rules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.feature.reposettings.Actor
import io.github.kuucheen.bettergithub.feature.reposettings.ActorKind
import io.github.kuucheen.bettergithub.feature.reposettings.CardScope
import io.github.kuucheen.bettergithub.feature.reposettings.CardCheckbox
import io.github.kuucheen.bettergithub.feature.reposettings.Choice
import io.github.kuucheen.bettergithub.feature.reposettings.ChoiceRow
import io.github.kuucheen.bettergithub.feature.reposettings.PromptDialog
import io.github.kuucheen.bettergithub.feature.reposettings.branches.EnvironmentsRow
import io.github.kuucheen.bettergithub.feature.reposettings.branches.NestedRow
import io.github.kuucheen.bettergithub.feature.reposettings.branches.StatusCheck
import io.github.kuucheen.bettergithub.feature.reposettings.branches.statusChecks

internal typealias EditRuleset = (Ruleset.() -> Ruleset) -> Unit

private val mergeMethods = listOf(Choice("merge", "Merge"), Choice("squash", "Squash"), Choice("rebase", "Rebase"))
private val approvalCounts = (0..10).map { Choice(it, "$it") }

/** The switch of one rule and, while it is on, its options. */
internal fun CardScope.ruleRows(type: RuleType, ruleset: Ruleset, repo: RepoId, edit: EditRuleset) {
    val rule = ruleset.rule(type)
    row { SwitchRow(type.title, rule != null, { on -> edit { toggle(type, on) } }, description = type.description) }
    if (rule == null) return

    fun option(text: String, name: String) =
        row { SwitchRow(text, rule.parameters.flag(name), { on -> edit { withParameter(type, name, on) } }, NestedRow) }

    fun number(text: String, name: String, unit: String) =
        row { NumberRow(text, rule.parameters.number(name), unit) { value -> edit { withParameter(type, name, value) } } }

    fun <T : Any> choice(text: String, name: String, options: List<Choice<T>>, selected: T) =
        row { ChoiceRow(text, options, selected, { value -> edit { withParameter(type, name, value) } }, modifier = NestedRow) }

    when (type) {
        RuleType.PullRequest -> {
            choice(
                "Required approvals", "required_approving_review_count", approvalCounts,
                rule.parameters.number("required_approving_review_count"),
            )
            option("Dismiss stale pull request approvals when new commits are pushed", "dismiss_stale_reviews_on_push")
            option("Require review from Code Owners", "require_code_owner_review")
            option("Require approval of the most recent reviewable push", "require_last_push_approval")
            option("Require conversation resolution before merging", "required_review_thread_resolution")
            mergeMethodRows(rule) { methods -> edit { withParameter(type, "allowed_merge_methods", methods) } }
        }
        RuleType.StatusChecks -> {
            option("Require branches to be up to date before merging", "strict_required_status_checks_policy")
            option("Do not require status checks on creation", "do_not_enforce_on_create")
            checkRows(rule, repo) { checks -> edit { withChecks(checks) } }
        }
        RuleType.Deployments -> row {
            EnvironmentsRow(
                repo, rule.parameters?.get("required_deployment_environments").strings(),
                { edit { withParameter(type, "required_deployment_environments", it) } },
            )
        }
        RuleType.MergeQueue -> {
            choice(
                "Merge method", "merge_method", mergeMethods.map { Choice(it.value.uppercase(), it.title) },
                rule.parameters.text("merge_method"),
            )
            groupingRow(rule, edit)
            number("Build concurrency", "max_entries_to_build", "")
            number("Minimum group size", "min_entries_to_merge", "")
            number("Maximum group size", "max_entries_to_merge", "")
            number("Wait time to meet minimum group size", "min_entries_to_merge_wait_minutes", "minutes")
            number("Status check timeout", "check_response_timeout_minutes", "minutes")
        }
        RuleType.CopilotReview -> {
            option("Review new pushes", "review_on_push")
            option("Review draft pull requests", "review_draft_pull_requests")
        }
        RuleType.FilePaths, RuleType.FileExtensions -> textRows(type, rule, edit)
        RuleType.PathLength -> number("Maximum length", "max_file_path_length", "characters")
        RuleType.FileSize -> number("Maximum size", "max_file_size", "MB")
        else -> Unit
    }
}

private fun CardScope.groupingRow(rule: Rule, edit: EditRuleset) = row {
    SwitchRow(
        "Only merge non-failing pull requests", rule.parameters.text("grouping_strategy") != "HEADGREEN",
        { on -> edit { withParameter(RuleType.MergeQueue, "grouping_strategy", if (on) "ALLGREEN" else "HEADGREEN") } }, NestedRow,
    )
}

private fun CardScope.mergeMethodRows(rule: Rule, onChange: (List<String>) -> Unit) {
    // Older rulesets don't name any, which allows all of them.
    val allowed = rule.parameters?.get("allowed_merge_methods")?.strings() ?: mergeMethods.map { it.value }
    mergeMethods.forEach { method ->
        val isOn = method.value in allowed
        row {
            CardCheckbox(
                if (method.value == "merge") "Allow merge commits" else "Allow ${method.title.lowercase()} merging", isOn,
                { on -> onChange(mergeMethods.map { it.value }.filter { if (it == method.value) on else it in allowed }) },
                NestedRow, enabled = !isOn || allowed.size > 1,
            )
        }
    }
}

/** Rulesets name the apps of checks by number, so the name is only known for checks that ran lately. */
private fun CardScope.checkRows(rule: Rule, repo: RepoId, onChange: (List<RequiredCheck>) -> Unit) {
    val checks = rule.parameters?.let(::requiredChecks).orEmpty().map { check ->
        StatusCheck(check.context, check.integrationId?.let { Actor(ActorKind.App, "app:$it", it, "$it", "App $it", null) })
    }
    statusChecks(checks, { new -> onChange(new.map(StatusCheck::toRequired).distinct()) }, repo)
}

private fun CardScope.textRows(type: RuleType, rule: Rule, edit: EditRuleset) {
    val name = type.listParameter ?: return
    val values = rule.parameters?.get(name).strings()
    values.forEach { value ->
        row {
            ActionListItem(
                value, NestedRow,
                trailing = { IconButton(Octicons.X16, "Remove $value", { edit { withParameter(type, name, values - value) } }) },
            )
        }
    }
    row {
        var adding by remember { mutableStateOf(false) }
        val thing = if (type == RuleType.FileExtensions) "file extension" else "file path"
        ActionListItem("Add $thing", NestedRow, icon = Octicons.Plus16, onClick = { adding = true })
        if (adding) {
            PromptDialog(
                "Restrict a $thing", thing.replaceFirstChar(Char::uppercase), "Add",
                { edit { withParameter(type, name, (values + it).distinct()) } },
                { adding = false }, placeholder = if (type == RuleType.FileExtensions) "*.jar" else "secrets/**/*",
            )
        }
    }
}

@Composable
private fun NumberRow(text: String, value: Int, unit: String, onChange: (Int) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    ActionListItem(text, NestedRow, description = "$value $unit".trim(), onClick = { editing = true })
    if (editing) {
        PromptDialog(
            text, if (unit.isEmpty()) "Number" else unit.replaceFirstChar(Char::uppercase), "Apply", { onChange(it.toInt()) },
            { editing = false },
            initial = "$value", isValid = { number -> number.toIntOrNull()?.let { it >= 0 } == true },
        )
    }
}

/** The options of a rule in words, for the read-only view. */
internal fun Rule.details(): List<String> {
    fun on(name: String, text: String) = text.takeIf { parameters.flag(name) }
    return when (RuleType.of(type)) {
        RuleType.PullRequest -> listOfNotNull(
            plural(parameters.number("required_approving_review_count"), "required approval"),
            on("dismiss_stale_reviews_on_push", "Dismisses stale approvals when new commits are pushed"),
            on("require_code_owner_review", "Requires review from Code Owners"),
            on("require_last_push_approval", "Requires approval of the most recent reviewable push"),
            on("required_review_thread_resolution", "Requires conversation resolution"),
            parameters?.get("allowed_merge_methods")?.strings()?.let { "Allowed merge methods: ${it.joinToString()}" },
        )
        RuleType.StatusChecks -> parameters?.let(::requiredChecks).orEmpty().map { it.context } +
            listOfNotNull(on("strict_required_status_checks_policy", "Branches must be up to date before merging"))
        RuleType.Deployments -> parameters?.get("required_deployment_environments").strings()
        RuleType.MergeQueue -> listOf("Merge method: ${parameters.text("merge_method").lowercase()}")
        RuleType.CopilotReview -> listOfNotNull(
            on("review_on_push", "Reviews new pushes"), on("review_draft_pull_requests", "Reviews draft pull requests"),
        )
        RuleType.FilePaths, RuleType.FileExtensions -> RuleType.of(type)?.listParameter?.let { parameters?.get(it) }.strings()
        RuleType.PathLength -> listOf("At most ${parameters.number("max_file_path_length")} characters")
        RuleType.FileSize -> listOf("At most ${parameters.number("max_file_size")} MB")
        else -> parameters.text("pattern").ifEmpty { null }.let(::listOfNotNull)
    }
}
