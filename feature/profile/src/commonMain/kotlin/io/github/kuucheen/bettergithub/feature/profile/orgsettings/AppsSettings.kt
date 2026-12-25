package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.formatDate
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Serializable
data class AppInstallation(
    val id: Long,
    val appSlug: String,
    val htmlUrl: String,
    val repositorySelection: String,
    val permissions: Map<String, String> = emptyMap(),
    val createdAt: Instant,
    val suspendedAt: Instant? = null,
)

class AppsSettingsModel(org: String, github: GitHubClient) : ScreenModel() {
    val installations: Pager<AppInstallation> =
        pager(AppInstallation::id) { cursor -> github.getPage("/orgs/$org/installations", cursor, itemsKey = "installations") }
}

@Composable
internal fun AppsSettings(org: String, model: AppsSettingsModel = koinViewModel { parametersOf(org) }) {
    OrgSettingsPage(org, OrgSettingsSection.Apps, model) {
        PagedList(
            pager = model.installations,
            key = { it.id },
            empty = {
                Blankslate("No installed GitHub Apps", description = "Apps add features to the repositories of $org.", icon = Octicons.Apps24)
            },
        ) { AppRow(it) }
    }
}

/** GitHub only lets owners configure installations on the website, which the row opens. */
@Composable
private fun AppRow(app: AppInstallation) {
    val navigator = LocalNavigator.current
    val muted = PrimerTheme.colors.foreground.muted
    val access = if (app.repositorySelection == "all") "All repositories" else "Selected repositories"
    ActionListItem(
        app.appSlug,
        description = "$access · ${plural(app.permissions.size, "permission")} · installed ${app.createdAt.formatDate()}",
        icon = Octicons.Apps16,
        onClick = { navigator.openInBrowser(app.htmlUrl) },
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (app.suspendedAt != null) Label("Suspended", variant = LabelVariant.Attention)
                Octicon(Octicons.LinkExternal16, "Configure on the web", tint = muted)
            }
        },
    )
}
