package io.github.kuucheen.bettergithub.feature.code.push

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.RadioButton
import io.github.kuucheen.bettergithub.core.designsystem.Spinner
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.graphql.type.Commit
import io.github.kuucheen.bettergithub.core.ui.ErrorState
import io.github.kuucheen.bettergithub.core.ui.LoadState
import io.github.kuucheen.bettergithub.feature.code.shared.branchNameProblem
import io.github.kuucheen.bettergithub.feature.code.shared.suggestBranchName
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Asks for the message and the branch of a commit with [edits], and makes it. [branch] is the one on screen, null for
 * the default branch. [base] is the commit the edits were made on. [onPushed] is called when everything is on GitHub.
 */
@Composable
fun PushSheet(
    repo: RepoId,
    branch: String?,
    base: String?,
    edits: List<FileEdit>,
    onDismiss: () -> Unit,
    onPushed: (PushResult) -> Unit,
    model: PushModel = koinViewModel(key = "push:$repo:$branch") { parametersOf(repo, branch) },
) {
    val state by model.target.state.collectAsStateWithLifecycle()
    val canWrite = state.valueOrNull?.canWrite != false
    SideEffect { model.onPushed = onPushed }
    val close = {
        model.forgetError()
        onDismiss()
    }
    BottomSheet(close, if (canWrite) "Commit changes" else "Propose changes") {
        when (val current = state) {
            LoadState.Loading -> Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { Spinner() }
            is LoadState.Failed -> ErrorState(current.error, model.target::refresh)
            is LoadState.Loaded -> PushForm(repo, current.value, base, edits, model)
        }
    }
}

@Composable
private fun PushForm(
    repo: RepoId,
    target: PushTarget,
    base: String?,
    edits: List<FileEdit>,
    model: PushModel,
) {
    val suggestion = remember(edits) { suggestMessage(edits) }
    val suggestedBranch by model.suggestedBranch.state.collectAsStateWithLifecycle()
    val error by model.error.collectAsStateWithLifecycle()
    val isPushing by model.isPushing.collectAsStateWithLifecycle()
    var headline by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var branchName by rememberSaveable { mutableStateOf<String?>(null) }
    var onNewBranch by rememberSaveable { mutableStateOf(target.obstacle != null || !target.canWrite) }
    val newBranch = suggestBranchName(branchName ?: suggestedBranch.valueOrNull.orEmpty())
    val problem = if (onNewBranch) branchNameProblem(newBranch) else null
    Column(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp)) {
        if (!target.canWrite) {
            Banner(
                "You don't have write access to $repo. Your change goes to a new branch in your fork, " +
                    "from where you can propose it with a pull request.",
            )
        }
        FormField("Commit message", hint = if (headline.length > 72) "Messages are easier to read with up to 72 characters" else null) {
            TextInput(headline, { headline = it }, placeholder = suggestion, enabled = !isPushing)
        }
        FormField("Extended description") {
            TextInput(
                description,
                { description = it },
                placeholder = "Add an optional extended description…",
                minLines = 3,
                maxLines = 8,
                enabled = !isPushing,
            )
        }
        if (target.branch != null && target.canWrite) BranchChoice(target, onNewBranch) { onNewBranch = it }
        if (onNewBranch) {
            FormField("New branch", error = problem.takeIf { newBranch.isNotEmpty() }) {
                TextInput(
                    branchName ?: suggestedBranch.valueOrNull.orEmpty(),
                    { branchName = it },
                    monospace = true,
                    leadingIcon = Octicons.GitBranch16,
                    enabled = !isPushing,
                )
            }
        }
        error?.let { Banner(it, variant = BannerVariant.Critical) }
        Button(
            if (target.canWrite && !onNewBranch) "Commit changes" else "Propose changes",
            {
                val message = CommitMessage(headline.trim().ifEmpty { suggestion }, description.trim())
                model.push(edits, message, newBranch.takeIf { onNewBranch }, base)
            },
            Modifier.fillMaxWidth(),
            ButtonVariant.Primary,
            enabled = problem == null,
            loading = isPushing,
        )
    }
}

@Composable
private fun BranchChoice(target: PushTarget, onNewBranch: Boolean, onChange: (Boolean) -> Unit) {
    val caption = PrimerTheme.typography.caption
    Column {
        Choice(selected = !onNewBranch, enabled = !target.isLocked, onSelect = { onChange(false) }) {
            Text("Commit directly to the ${target.branch} branch")
            target.obstacle?.let { Text(it, style = caption, color = PrimerTheme.colors.foreground.attention) }
        }
        Choice(selected = onNewBranch, enabled = true, onSelect = { onChange(true) }) {
            Text("Create a new branch for this commit and start a pull request")
        }
    }
}

@Composable
private fun Choice(selected: Boolean, enabled: Boolean, onSelect: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(
            selected,
            enabled,
            Role.RadioButton,
            onClick = onSelect,
        ).heightIn(min = 44.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null, enabled = enabled)
        Column(content = content)
    }
}

/**
 * Goes on to the form for a pull request after a commit to a new branch, and calls [onDirect] otherwise.
 * Going back from the form leads to the current screen, unless that [isFinished] because it was only there to make the commit.
 */
fun Navigator.afterPush(repo: RepoId, result: PushResult, isFinished: Boolean = false, onDirect: (branch: String?) -> Unit) {
    when (result) {
        is PushResult.Direct -> onDirect(result.branch)
        is PushResult.NewBranch -> {
            val form = Route.NewPull(repo, result.base, result.head)
            if (isFinished) replace(form) else navigate(form)
        }
    }
}
