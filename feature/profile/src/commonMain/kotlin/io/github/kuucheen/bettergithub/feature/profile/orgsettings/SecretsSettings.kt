package io.github.kuucheen.bettergithub.feature.profile.orgsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Divider
import io.github.kuucheen.bettergithub.core.designsystem.Label
import io.github.kuucheen.bettergithub.core.designsystem.LabelVariant
import io.github.kuucheen.bettergithub.core.designsystem.NavTab
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.UnderlineNav
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.ui.PagedList
import io.github.kuucheen.bettergithub.core.ui.Pager
import io.github.kuucheen.bettergithub.core.ui.ScreenModel
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** What is stored for workflows and others. [path] is where the REST API lists it. */
enum class SecretKind(val title: String, val path: String, val itemsKey: String, val plural: String) {
    Secrets("Secrets", "actions/secrets", "secrets", "secrets for GitHub Actions"),
    Variables("Variables", "actions/variables", "variables", "variables"),
    Dependabot("Dependabot", "dependabot/secrets", "secrets", "secrets for Dependabot"),
    Codespaces("Codespaces", "codespaces/secrets", "secrets", "secrets for Codespaces"),
}

/** A secret or variable. GitHub never tells the [value] of secrets. */
@Serializable
data class SecretEntry(val name: String, val visibility: String, val updatedAt: Instant, val value: String? = null)

class SecretsSettingsModel(private val org: String, private val github: GitHubClient) : ScreenModel() {
    private val pagers = SecretKind.entries.associateWith(::pagerOf)

    fun entries(kind: SecretKind): Pager<SecretEntry> = pagers.getValue(kind)

    private fun pagerOf(kind: SecretKind): Pager<SecretEntry> =
        pager(SecretEntry::name) { cursor -> github.getPage("/orgs/$org/${kind.path}", cursor, itemsKey = kind.itemsKey) }
}

@Composable
internal fun SecretsSettings(org: String, model: SecretsSettingsModel = koinViewModel { parametersOf(org) }) {
    var kind by rememberSaveable { mutableStateOf(SecretKind.Secrets) }
    OrgSettingsPage(org, OrgSettingsSection.Secrets, model) {
        UnderlineNav(SecretKind.entries.map { NavTab(it.title) }, kind.ordinal, { kind = SecretKind.entries[it] })
        Divider(color = PrimerTheme.colors.border.default)
        PagedList(
            pager = model.entries(kind),
            key = { it.name },
            empty = { Blankslate("There are no ${kind.plural} for the organization", icon = Octicons.KeyAsterisk24) },
        ) { SecretRow(it) }
    }
}

@Composable
private fun SecretRow(entry: SecretEntry) {
    val visibility = when (entry.visibility) {
        "all" -> "All repositories"
        "private" -> "Private repositories"
        else -> "Selected repositories"
    }
    val muted = PrimerTheme.colors.foreground.muted
    ActionListItem(leading = { Octicon(if (entry.value == null) Octicons.Lock16 else Octicons.Note16, null, tint = muted) }) {
        Text(entry.name, style = PrimerTheme.typography.codeBlock, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (entry.value != null) {
            Text(entry.value, style = PrimerTheme.typography.bodySmall, color = muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Label(visibility, variant = LabelVariant.Muted)
            MutedText("Updated ${entry.updatedAt.relativeTime()}")
        }
    }
}
