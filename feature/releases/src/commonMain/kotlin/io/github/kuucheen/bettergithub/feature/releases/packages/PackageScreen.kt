package io.github.kuucheen.bettergithub.feature.releases.packages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.data.AccountManager
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.ActionMenu
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.IconButton
import io.github.kuucheen.bettergithub.core.designsystem.KebabButton
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.MenuItem
import io.github.kuucheen.bettergithub.core.designsystem.NavigationRow
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerShape
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SectionHeader
import io.github.kuucheen.bettergithub.core.designsystem.SegmentedControl
import io.github.kuucheen.bettergithub.core.designsystem.TopBar
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.navigation.Route
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import io.github.kuucheen.bettergithub.core.ui.ShowMessages
import io.github.kuucheen.bettergithub.core.ui.rememberCopy
import io.github.kuucheen.bettergithub.feature.releases.ReleaseChanges
import io.github.kuucheen.bettergithub.feature.releases.graphql.CanAdministerQuery
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** A package and whether the user may delete it or its versions. */
data class PackageDetails(val info: PackageInfo, val canDelete: Boolean)

class PackageModel(
    private val login: String,
    private val type: String,
    private val name: String,
    private val github: GitHubClient,
    private val accounts: AccountManager,
    private val changes: ReleaseChanges,
) : ScreenModel() {
    private var knownOwner: PackageOwner? = null

    val details: Loader<PackageDetails> = freshLoader { PackageDetails(github.get<PackageInfo>(path()), canDelete()) }

    private val _showsDeleted = MutableStateFlow(false)
    val showsDeleted: StateFlow<Boolean> = _showsDeleted.asStateFlow()

    val versions: Pager<PackageVersion> = pager(PackageVersion::id) { cursor ->
        github.getPage<PackageVersion>("${path()}/versions", cursor, "state" to if (showsDeleted.value) "deleted" else "active")
    }

    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    init {
        viewModelScope.launch { showsDeleted.drop(1).collect { versions.refresh(clear = true) } }
    }

    fun showDeleted(deleted: Boolean) {
        _showsDeleted.value = deleted
    }

    private suspend fun owner(): PackageOwner = knownOwner ?: github.packageOwner(login).also { knownOwner = it }

    private suspend fun path(): String = owner().packagePath(type, name)

    private suspend fun canDelete(): Boolean = if (owner().isOrganization) {
        github.query(CanAdministerQuery(login)).organization?.viewerCanAdminister == true
    } else {
        accounts.state.value.active?.login.equals(login, ignoreCase = true)
    }

    fun deletePackage() {
        action {
            github.delete(path())
            _deleted.value = true
            changes.notify(login)
        }
    }

    fun deleteVersion(version: PackageVersion) = moveVersion(version) { github.delete("${path()}/versions/${version.id}") }

    fun restoreVersion(version: PackageVersion) = moveVersion(version) { github.post<Unit>("${path()}/versions/${version.id}/restore") }

    /** Takes a version out of the shown list, since it changes to the other one. */
    private fun moveVersion(version: PackageVersion, change: suspend () -> Unit) {
        versions.update { it - version }
        action("version:${version.id}", onError = { versions.refresh() }) { change() }
    }
}

@Composable
fun PackageScreen(login: String, type: String, name: String) {
    val model = koinViewModel<PackageModel>(key = "package:$login/$type/$name") { parametersOf(login, type, name) }
    val navigator = LocalNavigator.current
    val details by model.details.state.collectAsStateWithLifecycle()
    val deleted by model.deleted.collectAsStateWithLifecycle()
    ShowMessages(model)
    LaunchedEffect(deleted) { if (deleted) navigator.back() }
    Column(Modifier.fillMaxSize()) {
        TopBar(name, subtitle = login, onBack = navigator::back) { details.valueOrNull?.let { PackageMenu(it, model) } }
        LoadContent(model.details) { PackageContent(login, it, model) }
    }
}

@Composable
private fun PackageMenu(details: PackageDetails, model: PackageModel) {
    val navigator = LocalNavigator.current
    var deleting by remember { mutableStateOf(false) }
    val url = details.info.htmlUrl
    val items = buildList {
        add(MenuItem("Share", Octicons.ShareAndroid16) { navigator.share(url) })
        add(MenuItem("Open in browser", Octicons.LinkExternal16) { navigator.openInBrowser(url) })
        if (details.canDelete) add(MenuItem("Delete package", Octicons.Trash16, danger = true, startsGroup = true) { deleting = true })
    }
    ActionMenu(items) { open -> KebabButton(open) }
    if (deleting) {
        ConfirmDialog(
            title = "Delete this package?",
            text = "All versions of ${details.info.name} are deleted, and projects that depend on them will stop working. " +
                "You can restore the package on github.com within 30 days.",
            confirmText = "Delete this package",
            onConfirm = model::deletePackage,
            onDismiss = { deleting = false },
            danger = true,
            confirmationPhrase = details.info.name,
        )
    }
}

@Composable
private fun PackageContent(login: String, details: PackageDetails, model: PackageModel) {
    val info = details.info
    val showsDeleted by model.showsDeleted.collectAsStateWithLifecycle()
    val versions by model.versions.state.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<PackageVersion?>(null) }
    val newest = versions.items.firstOrNull { it.tags.isNotEmpty() } ?: versions.items.firstOrNull()
    PagedList(
        model.versions,
        key = PackageVersion::id,
        header = {
            item(key = "heading") { PackageHeading(login, info, newest.takeIf { !showsDeleted }) }
            item(key = "versions") {
                SectionHeader("Versions", count = info.versionCount)
                if (details.canDelete) {
                    SegmentedControl(
                        listOf("Active", "Deleted"), if (showsDeleted) 1 else 0, { model.showDeleted(it == 1) },
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        },
        empty = { Blankslate(if (showsDeleted) "No deleted versions" else "No versions", icon = Octicons.Versions24) },
    ) { version ->
        VersionRow(login, info, version, details.canDelete, onDelete = { deleting = version }, onRestore = { model.restoreVersion(version) })
    }
    deleting?.let { version ->
        ConfirmDialog(
            title = "Delete version ${version.title}?",
            text = "Projects that depend on this version will stop working. You can restore it within 30 days.",
            confirmText = "Delete this version",
            onConfirm = { model.deleteVersion(version) },
            onDismiss = { deleting = null },
            danger = true,
        )
    }
}

@Composable
private fun PackageHeading(login: String, info: PackageInfo, version: PackageVersion?) {
    val navigator = LocalNavigator.current
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Octicon(info.packageType.icon, null, tint = PrimerTheme.colors.foreground.muted)
                Text(info.packageType.title)
                Label(info.visibility.replaceFirstChar { it.uppercase() }, variant = LabelVariant.Muted)
            }
            if (!info.description.isNullOrBlank()) Text(info.description)
            Text(
                if (info.packageType == PackageType.Maven) "Add this to your pom.xml" else "Install from the command line",
                style = PrimerTheme.typography.titleSmall,
            )
            CommandBox(installCommand(info.packageType, login, info.name, version))
        }
        info.repository?.let { repository ->
            Divider()
            NavigationRow(
                repository.fullName, Octicons.Repo16, { RepoId.parse(repository.fullName)?.let { navigator.navigate(Route.Repo(it)) } },
            )
        }
        Divider()
    }
}

@Composable
private fun CommandBox(command: String) {
    val copy = rememberCopy()
    val colors = PrimerTheme.colors
    Row(
        Modifier.fillMaxWidth().background(colors.background.muted, PrimerShape).border(1.dp, colors.border.default, PrimerShape)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            command,
            Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
            style = PrimerTheme.typography.codeBlock,
            softWrap = false,
        )
        IconButton(Octicons.Copy16, "Copy", { copy(command) }, iconSize = 16.dp)
    }
}

@Composable
private fun VersionRow(
    login: String,
    info: PackageInfo,
    version: PackageVersion,
    canDelete: Boolean,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
) {
    val copy = rememberCopy()
    val muted = PrimerTheme.colors.foreground.muted
    val isDeleted = version.deletedAt != null
    val menu = buildList {
        if (!isDeleted) add(
            MenuItem("Copy install command", Octicons.Copy16) { copy(installCommand(info.packageType, login, info.name, version)) },
        )
        if (canDelete && isDeleted) add(MenuItem("Restore version", Octicons.History16, onClick = onRestore))
        if (canDelete && !isDeleted) add(
            MenuItem("Delete version", Octicons.Trash16, danger = true, startsGroup = true, onClick = onDelete),
        )
    }
    ActionListItem(
        leading = { Octicon(Octicons.Tag16, null, tint = muted) },
        trailing = if (menu.isEmpty()) null else ({
            ActionMenu(
                menu,
            ) { open -> KebabButton(open, contentDescription = "Options for ${version.title}") }
        }),
    ) {
        Text(version.title, style = PrimerTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        val otherTags = version.tags.drop(1)
        if (otherTags.isNotEmpty()) {
            Text(
                otherTags.joinToString(),
                style = PrimerTheme.typography.bodySmall,
                color = muted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val time = version.deletedAt?.let { "Deleted ${it.relativeTime()}" } ?: "Published ${version.updatedAt.relativeTime()}"
        Text(time, style = PrimerTheme.typography.caption, color = muted)
    }
}
