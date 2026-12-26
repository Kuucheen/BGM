package io.github.kuucheen.bettergithub.feature.widgets

/** How a widget arranges its content. */
enum class WidgetLayout { List, Tiles, Contributions, Streak, Repository }

/**
 * Every widget there is, on Android and iOS alike. The names are stored by both systems for the widgets on the home screen, so they
 * must not change.
 *
 * A new one needs a loader in [WidgetLoader], a receiver in the Android app and an entry in `WidgetKind.swift`.
 */
enum class WidgetKind(
    val title: String,
    val icon: WidgetIcon,
    val layout: WidgetLayout,
    /** What to say when there is nothing to show. */
    val emptyText: String,
    /** The page behind the title, below the address of GitHub or, for [needsRepository], of the repository. */
    val path: String,
    val needsRepository: Boolean = false,
) {
    Inbox("Notifications", WidgetIcon.Inbox, WidgetLayout.List, "All caught up!", "notifications"),
    Pulls("Pull requests", WidgetIcon.PullRequest, WidgetLayout.List, "You have no open pull requests.", "pulls"),
    Reviews("Review requests", WidgetIcon.Eye, WidgetLayout.List, "Nobody is waiting for your review.", "pulls/review-requested"),
    Issues("Assigned issues", WidgetIcon.IssueOpened, WidgetLayout.List, "No open issues are assigned to you.", "issues/assigned"),
    Work("My work", WidgetIcon.Home, WidgetLayout.Tiles, "", ""),
    Contributions("Contributions", WidgetIcon.Graph, WidgetLayout.Contributions, "", ""),
    Streak("Streak", WidgetIcon.Flame, WidgetLayout.Streak, "", ""),
    Favorites("Favorites", WidgetIcon.Star, WidgetLayout.List, "Add repositories to your favorites on the start page of the app.", ""),
    Releases("New releases", WidgetIcon.Tag, WidgetLayout.List, "The repositories you starred have no releases.", ""),
    Trending("Trending", WidgetIcon.Flame, WidgetLayout.List, "Nothing new here.", "trending"),
    Shortcuts("Shortcuts", WidgetIcon.Rocket, WidgetLayout.Tiles, "", ""),
    Repository("Repository", WidgetIcon.Repo, WidgetLayout.Repository, "", "", needsRepository = true),
    Runs("Workflow runs", WidgetIcon.Play, WidgetLayout.List, "No workflows have run yet.", "actions", needsRepository = true),
    OpenIssues("Repository issues", WidgetIcon.IssueOpened, WidgetLayout.List, "No issues are open.", "issues", needsRepository = true),
    OpenPulls(
        "Repository pull requests",
        WidgetIcon.PullRequest,
        WidgetLayout.List,
        "No pull requests are open.",
        "pulls",
        needsRepository = true,
    ),
}

/** One kind of content. Widgets of the same [kind] differ in their [repository], which is null for kinds that need none. */
data class WidgetKey(val kind: WidgetKind, val repository: String? = null) {
    /** `Inbox` or `Runs:owner/name` */
    override fun toString() = if (repository == null) kind.name else "${kind.name}:$repository"

    companion object {
        /** Reads what [toString] wrote. Null for unknown kinds, and for a missing repository. */
        fun parse(text: String): WidgetKey? {
            val kind = WidgetKind.entries.firstOrNull { it.name == text.substringBefore(':') } ?: return null
            val repository = text.substringAfter(':', "").takeIf { it.isRepositoryName() }
            return WidgetKey(kind, repository.takeIf { kind.needsRepository }).takeIf { kind.needsRepository == (repository != null) }
        }
    }
}

private val repositoryName = Regex("""[\w.-]+/[\w.-]+""")

/** Whether this looks like `owner/name`. */
fun String.isRepositoryName() = repositoryName.matches(this)
