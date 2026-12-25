package io.github.kuucheen.bettergithub.feature.reposettings.access

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.kuucheen.bettergithub.core.common.formatDateTime
import io.github.kuucheen.bettergithub.core.common.plural
import io.github.kuucheen.bettergithub.core.designsystem.ActionListItem
import io.github.kuucheen.bettergithub.core.designsystem.Banner
import io.github.kuucheen.bettergithub.core.designsystem.BannerVariant
import io.github.kuucheen.bettergithub.core.designsystem.BottomSheet
import io.github.kuucheen.bettergithub.core.designsystem.SwitchRow
import io.github.kuucheen.bettergithub.core.designsystem.generated.Octicons
import io.github.kuucheen.bettergithub.core.navigation.RepoId
import io.github.kuucheen.bettergithub.core.network.GitHubClient
import io.github.kuucheen.bettergithub.core.network.jsonBody
import io.github.kuucheen.bettergithub.core.ui.LoadContent
import io.github.kuucheen.bettergithub.core.ui.Loader
import io.github.kuucheen.bettergithub.feature.reposettings.CardCheckbox
import io.github.kuucheen.bettergithub.feature.reposettings.CardsPlaceholder
import io.github.kuucheen.bettergithub.feature.reposettings.Choice
import io.github.kuucheen.bettergithub.feature.reposettings.PromptDialog
import io.github.kuucheen.bettergithub.feature.reposettings.RiskyChange
import io.github.kuucheen.bettergithub.feature.reposettings.RiskyChangeDialog
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsCard
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsColumn
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsModel
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsPage
import io.github.kuucheen.bettergithub.feature.reposettings.SettingsSection
import io.github.kuucheen.bettergithub.feature.reposettings.ValueRow
import io.github.kuucheen.bettergithub.feature.reposettings.WebsiteRow
import io.github.kuucheen.bettergithub.feature.reposettings.choices
import io.github.kuucheen.bettergithub.feature.reposettings.optional
import kotlin.time.Instant
import kotlinx.serialization.Serializable
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Everything is null while there is no limit, because GitHub then answers with an empty object. */
@Serializable
data class InteractionLimit(val limit: String? = null, val origin: String? = null, val expiresAt: Instant? = null)

@Serializable
data class PullRequestCap(val enabled: Boolean, val maxOpenPullRequests: Int = 1, val includeDrafts: Boolean = false) {
    fun toBody() = jsonBody("enabled" to enabled, "max_open_pull_requests" to maxOpenPullRequests, "include_drafts" to includeDrafts)
}

data class ModerationSettings(val limit: InteractionLimit, val cap: PullRequestCap?)

class ModerationModel(repo: RepoId, private val github: GitHubClient) : SettingsModel() {
    private val path = "/repos/$repo/interaction-limits"

    val settings: Loader<ModerationSettings> = freshLoader {
        ModerationSettings(github.get(path), optional { github.get<PullRequestCap>("$path/pulls/creation-cap") })
    }

    fun limit(group: String, duration: String) {
        action(LIMIT) {
            val limit = github.put<InteractionLimit>(path, jsonBody("limit" to group, "expiry" to duration))
            settings.update { it.copy(limit = limit) }
        }
    }

    fun removeLimit(old: InteractionLimit) = settings.change(LIMIT, old, InteractionLimit(), { copy(limit = it) }) { github.delete(path) }

    fun setCap(old: PullRequestCap, new: PullRequestCap) =
        settings.change("cap", old, new, { copy(cap = it) }) { github.patch<Unit>("$path/pulls/creation-cap", new.toBody()) }

    private companion object {
        const val LIMIT = "limit"
    }
}

private const val NO_LIMIT = ""

private val limits = listOf(
    Choice(NO_LIMIT, "No limit"),
    Choice(
        "existing_users", "Limit to existing users",
        "Users that have recently created their account will be unable to interact with the repository.",
    ),
    Choice(
        "contributors_only", "Limit to prior contributors",
        "Users that have not previously committed to the default branch will be unable to interact with the repository.",
    ),
    Choice(
        "collaborators_only", "Limit to repository collaborators",
        "Users that are not collaborators will not be able to interact with the repository.",
    ),
)

private val durations = listOf(
    "one_day" to "24 hours", "three_days" to "3 days", "one_week" to "1 week", "one_month" to "1 month", "six_months" to "6 months",
)

@Composable
fun ModerationScreen(repo: RepoId, model: ModerationModel = koinViewModel { parametersOf(repo) }) {
    var choosing by remember { mutableStateOf<Choice<String>?>(null) }
    var risky by remember { mutableStateOf<RiskyChange?>(null) }
    RiskyChangeDialog(risky) { risky = null }
    SettingsPage("Moderation options", repo, SettingsSection.Moderation.path, model) {
        LoadContent(model.settings, placeholder = { CardsPlaceholder() }) { settings ->
            val limit = settings.limit
            val isOwn = limit.origin == null || limit.origin == "repository"
            SettingsColumn {
                if (limit.limit != null) {
                    val until = limit.expiresAt?.let { " until ${it.formatDateTime()}" }.orEmpty()
                    Banner(
                        if (isOwn) "Interactions are limited$until." else "The owner limits interactions in all repositories$until.",
                        variant = BannerVariant.Warning,
                    )
                }
                SettingsCard(
                    "Temporary interaction limits",
                    "Temporarily restrict which external users can interact with your repository (comment, open issues, or create pull " +
                        "requests) for a configurable period of time.",
                ) {
                    choices(limits, limit.limit ?: NO_LIMIT, isOwn) { group ->
                        when {
                            group != NO_LIMIT -> choosing = limits.first { it.value == group }
                            limit.limit != null -> risky = RiskyChange(
                                "Remove the limit", "Everybody will be able to comment, open issues and create pull requests again.", "Remove limit",
                            ) { model.removeLimit(limit) }
                        }
                    }
                }
                settings.cap?.let { cap -> CapCard(cap, model) { risky = it } }
                SettingsCard {
                    row { WebsiteRow("Code review limits and reported content", repo, "code_review_limits", icon = Octicons.Report16) }
                }
            }
        }
    }
    choosing?.let { group ->
        BottomSheet({ choosing = null }, "${group.title} for") {
            durations.forEach { (value, title) ->
                ActionListItem(
                    title,
                    onClick = {
                        choosing = null
                        model.limit(group.value, value)
                    },
                )
            }
        }
    }
}

@Composable
private fun CapCard(cap: PullRequestCap, model: ModerationModel, ask: (RiskyChange) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    SettingsCard("Pull request limits") {
        row {
            SwitchRow(
                "Limit open pull requests per user", cap.enabled,
                { on ->
                    val change = { model.setCap(cap, cap.copy(enabled = on)) }
                    if (on) change() else ask(
                        RiskyChange("Remove the limit", "Everybody will be able to open any number of pull requests.", "Remove limit", change),
                    )
                },
                description = "Users without write access can only have a certain number of pull requests open at a time.",
            )
        }
        if (cap.enabled) {
            row { ValueRow("At most", plural(cap.maxOpenPullRequests, "open pull request"), { editing = true }) }
            row { CardCheckbox("Count drafts too", cap.includeDrafts, { model.setCap(cap, cap.copy(includeDrafts = it)) }) }
        }
    }
    if (editing) {
        PromptDialog(
            "Limit open pull requests", "Pull requests per user", "Save", { model.setCap(cap, cap.copy(maxOpenPullRequests = it.toInt())) },
            { editing = false }, "${cap.maxOpenPullRequests}", isValid = { text -> text.toIntOrNull()?.let { it > 0 } == true },
        )
    }
}
