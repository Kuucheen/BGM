package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.conversation.graphql.RepoBranchesQuery
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.FormField
import io.github.kuucheen.bettergithub.core.designsystem.PrimerDialog
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.TextInput
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlinx.coroutines.launch

private class BranchStart(val name: String, val oid: String)

/** Creates a branch for an issue, named after it. [onCreate] throws a `GitHubException` to keep the dialog open. */
@Composable
fun CreateBranchDialog(
    repo: RepoId,
    issueNumber: Int,
    issueTitle: String,
    onCreate: suspend (name: String, oid: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(branchName(issueNumber, issueTitle)) }
    var chosen by remember { mutableStateOf<BranchStart?>(null) }
    var choosing by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val branches = rememberRemoteSearch(repo) { query ->
        val repository = query(RepoBranchesQuery(repo.owner, repo.name, query)).repository ?: throw GitHubException.NotFound()
        val default = repository.defaultBranchRef?.let { ref -> ref.target?.let { BranchStart(ref.name, it.oid) } }
        if (chosen == null) chosen = default
        val found = repository.refs?.nodes.orEmpty().mapNotNull { ref -> ref?.target?.let { BranchStart(ref.name, it.oid) } }
        (if (query == null) listOfNotNull(default) + found else found).distinctBy { it.name }
    }
    val start = chosen
    val create: () -> Unit = {
        if (start != null) {
            saving = true
            scope.launch {
                try {
                    onCreate(name.trim(), start.oid)
                    onDismiss()
                } catch (e: GitHubException) {
                    error = e.message
                } finally {
                    saving = false
                }
            }
        }
    }
    PrimerDialog(
        title = "Create a branch for this issue",
        onDismiss = { if (!saving) onDismiss() },
        buttons = {
            Button("Cancel", onDismiss, enabled = !saving)
            Button("Create branch", create, variant = ButtonVariant.Primary, enabled = start != null && name.isNotBlank(), loading = saving)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FormField("Branch name", error = error ?: branches.error) { TextInput(name, { name = it }, monospace = true) }
            FormField("Branch source") {
                Button(
                    text = start?.name ?: if (branches.loading) "Loading…" else "No branches",
                    onClick = { choosing = true },
                    leadingIcon = Octicons.GitBranch16,
                    trailingIcon = Octicons.TriangleDown16,
                    enabled = start != null,
                )
            }
        }
    }
    if (choosing) {
        SearchPanel(
            title = "Branch source",
            search = branches,
            selected = listOfNotNull(start),
            key = { it.name },
            onApply = { chosen = it.firstOrNull() },
            onDismiss = { choosing = false },
            placeholder = "Filter branches",
            emptyText = "No branches match",
            multiSelect = false,
        ) { Text(it.name, style = PrimerTheme.typography.codeInline) }
    }
}

private const val MAX_BRANCH_NAME = 100

/** The name github.com suggests: `12-the-title-in-lower-case`. */
internal fun branchName(number: Int, title: String): String {
    val words = title.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    return (listOf(number.toString()) + words).joinToString("-").take(MAX_BRANCH_NAME).trimEnd('-')
}
