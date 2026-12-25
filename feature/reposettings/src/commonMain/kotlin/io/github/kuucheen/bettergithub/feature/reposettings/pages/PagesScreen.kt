package io.github.kuucheen.bettergithub.feature.reposettings.pages

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Blankslate
import io.github.kuucheen.bettergithub.core.designsystem.Button
import io.github.kuucheen.bettergithub.core.designsystem.ButtonVariant
import io.github.kuucheen.bettergithub.core.designsystem.ConfirmDialog
import io.github.kuucheen.bettergithub.core.designsystem.Octicon
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.feature.reposettings.BranchPicker
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.Choice
import io.github.kuucheen.bettergithub.feature.reposettings.ChoiceRow
import io.github.kuucheen.bettergithub.feature.reposettings.ExplainedAction
import io.github.kuucheen.bettergithub.feature.reposettings.MutedText
import io.github.kuucheen.bettergithub.feature.reposettings.PromptDialog
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsColumn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import io.github.kuucheen.bettergithub.feature.reposettings.StatusText
import io.github.kuucheen.bettergithub.feature.reposettings.ValueRow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private val folders = listOf(Choice("/", "/ (root)"), Choice("/docs", "/docs"))

@Composable
fun PagesScreen(repo: RepoId, model: PagesModel = koinViewModel { parametersOf(repo) }) {
    SettingsPage("GitHub Pages", repo, SettingsSection.Pages.path, model) {
        LoadContent(model.pages, placeholder = { CardsPlaceholder() }) { state ->
            SettingsColumn {
                val site = state.site
                if (site == null) {
                    NewSite(repo, model)
                } else {
                    StatusCard(site)
                    SourceCard(repo, site, model)
                    DomainCard(site, model)
                    if (state.builds.isNotEmpty()) BuildsCard(state.builds, model)
                    UnpublishCard(repo, model)
                }
            }
        }
    }
}

@Composable
private fun NewSite(repo: RepoId, model: PagesModel) {
    val running by model.running.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    Blankslate(
        "GitHub Pages is currently disabled",
        description = "Host a site about your project from a branch of this repository, or build it with a GitHub Actions workflow of " +
            "your own.",
        icon = Octicons.Browser24,
    ) { Button("Deploy from a branch", { picking = true }, variant = ButtonVariant.Primary, loading = PagesModel.CREATE in running) }
    SettingsCard { row { ActionListItem("Use GitHub Actions instead", icon = Octicons.Play16, onClick = { model.create(null) }) } }
    var branch by rememberSaveable { mutableStateOf<String?>(null) }
    if (picking) BranchPicker(repo, "Branch of the site", null, { branch = it }, { picking = false })
    branch?.let {
        ConfirmDialog(
            "Publish $it",
            "The files in this branch will be published as a website. Usually everyone on the internet can see it, even if the repository is " +
                "private.",
            "Publish", { model.create(PagesSource(it)) }, { branch = null },
        )
    }
}

@Composable
private fun StatusCard(site: PagesSite) {
    val navigator = LocalNavigator.current
    val colors = PrimerTheme.colors.foreground
    SettingsCard {
        row {
            ActionListItem {
                when (site.status) {
                    "errored" -> StatusText("The last build failed", Octicons.XCircleFill16, colors.danger)
                    "building" -> StatusText("Your site is being built", Octicons.DotFill16, colors.attention)
                    "built" -> StatusText("Your site is live", Octicons.CheckCircleFill16, colors.success)
                    else -> StatusText("Your site is ready to be published", Octicons.Info16, colors.accent)
                }
                if (site.htmlUrl != null) MutedText(site.htmlUrl)
            }
        }
        site.htmlUrl?.let { url -> row { ActionListItem(
            "Visit site", icon = Octicons.LinkExternal16, onClick = { navigator.openInBrowser(url) },
        ) } }
    }
}

@Composable
private fun SourceCard(repo: RepoId, site: PagesSite, model: PagesModel) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val source = site.source
    SettingsCard("Build and deployment") {
        row {
            ChoiceRow(
                "Source",
                listOf(
                    Choice(false, "Deploy from a branch", "Best for simple sites that Jekyll or nothing builds"),
                    Choice(true, "GitHub Actions", "Best for using frameworks and customizing your build process"),
                ),
                site.usesWorkflow, { if (it) model.useWorkflow(site) else picking = true },
            )
        }
        if (!site.usesWorkflow) {
            row { ValueRow("Branch", source?.branch, { picking = true }) }
            if (source != null) row { ChoiceRow("Folder", folders, source.path, { model.setSource(site, source.copy(path = it)) }) }
        }
    }
    if (picking) BranchPicker(
        repo, "Branch of the site", source?.branch, { model.setSource(site, PagesSource(it, source?.path ?: "/")) }, { picking = false },
    )
}

@Composable
private fun DomainCard(site: PagesSite, model: PagesModel) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    var allowingHttp by rememberSaveable { mutableStateOf(false) }
    SettingsCard("Custom domain", "Custom domains allow you to serve your site from a domain other than github.io.") {
        row { ValueRow("Domain", site.cname, { editing = true }, description = site.httpsCertificate?.description?.ifEmpty { null }) }
        if (site.cname != null) row {
            ActionListItem(
                "Remove domain", icon = Octicons.Trash16, danger = true, onClick = { removing = true },
            )
        }
        row {
            SwitchRow(
                "Enforce HTTPS", site.httpsEnforced, { if (it) model.setHttps(site, true) else allowingHttp = true },
                description = when {
                    site.cname == null -> "Required for your site because it uses the default domain."
                    site.httpsCertificate?.state !in readyCertificates -> "Unavailable until the certificate for your domain is issued."
                    else -> "HTTPS encrypts what is sent between your site and its visitors."
                },
                enabled = site.cname != null && site.httpsCertificate?.state in readyCertificates,
            )
        }
    }
    if (editing) {
        PromptDialog(
            "Custom domain", "Domain", "Save", { model.setDomain(site, it) }, { editing = false }, site.cname.orEmpty(),
            placeholder = "www.example.com",
            hint = "Point its DNS records to GitHub Pages first.", isValid = { "." in it && "/" !in it && " " !in it },
        )
    }
    if (allowingHttp) {
        ConfirmDialog(
            "Allow HTTP", "Anyone between your site and its visitors could then read or change what is sent.", "Allow HTTP",
            { model.setHttps(site, false) }, { allowingHttp = false }, danger = true,
        )
    }
    if (removing) {
        ConfirmDialog(
            "Remove ${site.cname}",
            "Your site will no longer be reachable at this domain, which somebody else could then claim if its DNS records stay.",
            "Remove domain", { model.setDomain(site, null) }, { removing = false }, danger = true,
        )
    }
}

private val readyCertificates = setOf("issued", "uploaded", "approved", "authorized")

@Composable
private fun BuildsCard(builds: List<PagesBuild>, model: PagesModel) {
    val running by model.running.collectAsStateWithLifecycle()
    val colors = PrimerTheme.colors.foreground
    SettingsCard("Recent builds", action = { Button("Rebuild", model::rebuild, loading = PagesModel.REBUILD in running) }) {
        builds.forEach { build ->
            row {
                val (icon, color) = when (build.status) {
                    "built" -> Octicons.CheckCircleFill16 to colors.success
                    "errored" -> Octicons.XCircleFill16 to colors.danger
                    else -> Octicons.DotFill16 to colors.attention
                }
                ActionListItem(leading = { Octicon(icon, build.status, tint = color) }) {
                    Text(build.commit.take(7), style = PrimerTheme.typography.codeBlock)
                    MutedText(listOfNotNull(build.pusher?.login, build.createdAt.relativeTime()).joinToString(" · "))
                    build.error.message?.let { MutedText(it) }
                }
            }
        }
    }
}

@Composable
private fun UnpublishCard(repo: RepoId, model: PagesModel) {
    val running by model.running.collectAsStateWithLifecycle()
    var confirming by rememberSaveable { mutableStateOf(false) }
    SettingsCard(danger = true) {
        row {
            ExplainedAction(
                "Unpublish site", "Take the site offline and turn GitHub Pages off.", "Unpublish", { confirming = true },
                running = PagesModel.UNPUBLISH in running,
            )
        }
    }
    if (confirming) {
        ConfirmDialog(
            "Unpublish the site of $repo",
            "It will no longer be reachable, and the settings on this page will be lost. The files in your repository stay.",
            "Unpublish", model::unpublish, { confirming = false }, danger = true,
        )
    }
}
