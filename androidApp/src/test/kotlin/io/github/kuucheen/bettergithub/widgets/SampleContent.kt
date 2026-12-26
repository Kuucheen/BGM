package io.github.kuucheen.bettergithub.widgets

import io.github.kuucheen.bettergithub.feature.widgets.WidgetContent
import io.github.kuucheen.bettergithub.feature.widgets.WidgetContributions
import io.github.kuucheen.bettergithub.feature.widgets.WidgetIcon
import io.github.kuucheen.bettergithub.feature.widgets.WidgetKind
import io.github.kuucheen.bettergithub.feature.widgets.WidgetRow
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTile
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTone
import kotlin.random.Random
import kotlin.time.Clock

private const val HOME = "https://github.com"
private const val REPO = "octocat/hello-world"
private val now = Clock.System.now().epochSeconds

private fun row(
    title: String,
    detail: String,
    hoursAgo: Int,
    icon: WidgetIcon = WidgetIcon.PullRequest,
    tone: WidgetTone = WidgetTone.Success,
    status: String? = null,
    statusTone: WidgetTone = WidgetTone.Muted,
) = WidgetRow(icon, tone, title, detail, "$HOME/$REPO", now - hoursAgo * 3600, status, statusTone)

private fun issue(title: String, detail: String, hoursAgo: Int) = row(title, detail, hoursAgo, WidgetIcon.IssueOpened)

private fun tile(icon: WidgetIcon, tone: WidgetTone, title: String, value: String? = null) = WidgetTile(icon, tone, title, HOME, value)

private fun repository(name: String, stars: String, description: String) = WidgetRow(
    WidgetIcon.Repo, WidgetTone.Muted, name, description, "$HOME/$name", status = "$stars stars", statusTone = WidgetTone.Attention,
)

private fun list(vararg rows: WidgetRow, count: String? = null) = WidgetContent(now, count = count, rows = rows.toList())

/** What the pictures of the widgets show. */
internal fun sampleContent(kind: WidgetKind): WidgetContent = when (kind) {
    WidgetKind.Inbox -> list(
        row("Add dark mode to the settings", "$REPO #128", 1, status = "Review requested"),
        issue("Crash when the list is empty", "$REPO #131", 3).copy(status = "Mentioned"),
        row("v2.4.0", "octocat/spoon-knife", 9, WidgetIcon.Tag, WidgetTone.Muted, "Watching"),
        row("Ideas for the next release", "$REPO #97", 26, WidgetIcon.Discussion, WidgetTone.Muted, "Commented"),
        count = "7",
    )
    WidgetKind.Pulls, WidgetKind.OpenPulls -> list(
        row("Add dark mode to the settings", "$REPO #128", 1, status = "Ready to merge", statusTone = WidgetTone.Success),
        row("Load images only when needed", "$REPO #125", 5, status = "Checks failing", statusTone = WidgetTone.Danger),
        row("Rewrite the parser", "$REPO #119", 30, WidgetIcon.PullRequestDraft, WidgetTone.Muted, "Draft"),
        count = "3",
    )
    WidgetKind.Reviews -> list(
        row("Translate the start page", "$REPO #130", 2),
        row("Remember the last search", "octocat/spoon-knife #42", 7),
        row("Update the dependencies", "$REPO #127", 28),
        count = "3",
    )
    WidgetKind.Issues, WidgetKind.OpenIssues -> list(
        issue("Crash when the list is empty", "$REPO #131", 3),
        issue("Explain how to contribute", "$REPO #117", 20),
        issue("Support for keyboards", "octocat/spoon-knife #40", 50),
        count = "12",
    )
    WidgetKind.Work -> WidgetContent(
        now,
        tiles = listOf(
            tile(WidgetIcon.IssueOpened, WidgetTone.Success, "Issues", "12"),
            tile(WidgetIcon.PullRequest, WidgetTone.Accent, "Pulls", "3"),
            tile(WidgetIcon.Eye, WidgetTone.Attention, "Reviews", "3"),
            tile(WidgetIcon.Discussion, WidgetTone.Done, "Discussions", "5"),
            tile(WidgetIcon.Repo, WidgetTone.Muted, "Repositories", "48"),
            tile(WidgetIcon.Star, WidgetTone.Attention, "Starred", "1.2k"),
        ),
    )
    WidgetKind.Contributions, WidgetKind.Streak -> WidgetContent(now, contributions = contributions())
    WidgetKind.Favorites, WidgetKind.Trending -> list(
        repository(REPO, "2.9k", "My first repository on GitHub!"),
        repository("octocat/spoon-knife", "13.4k", "This repo is for demonstration purposes only."),
        repository("octocat/linguist", "580", "Detects the languages of a repository."),
    )
    WidgetKind.Releases -> list(
        row("hello-world v3.1.0", REPO, 4, WidgetIcon.Tag),
        row("spoon-knife v2.4.0", "octocat/spoon-knife", 30, WidgetIcon.Tag),
        row("linguist v9.0.1", "octocat/linguist", 80, WidgetIcon.Tag),
    )
    WidgetKind.Shortcuts -> WidgetContent(
        now,
        tiles = listOf(
            tile(WidgetIcon.Search, WidgetTone.Default, "Search"),
            tile(WidgetIcon.Inbox, WidgetTone.Accent, "Inbox"),
            tile(WidgetIcon.IssueOpened, WidgetTone.Success, "Issues"),
            tile(WidgetIcon.PullRequest, WidgetTone.Success, "Pulls"),
            tile(WidgetIcon.Flame, WidgetTone.Danger, "Trending"),
            tile(WidgetIcon.Plus, WidgetTone.Muted, "New repository"),
        ),
    )
    WidgetKind.Repository -> WidgetContent(
        now,
        description = "My first repository on GitHub!",
        tiles = listOf(
            tile(WidgetIcon.Star, WidgetTone.Attention, "Stars", "2.9k"),
            tile(WidgetIcon.Fork, WidgetTone.Muted, "Forks", "412"),
            tile(WidgetIcon.IssueOpened, WidgetTone.Success, "Issues", "12"),
            tile(WidgetIcon.PullRequest, WidgetTone.Success, "Pulls", "3"),
        ),
        rows = listOf(
            row("Load images when needed", "Latest commit", 2, WidgetIcon.Commit, WidgetTone.Muted, "Checks passed", WidgetTone.Success),
            row("v3.1.0", "Latest release", 90, WidgetIcon.Tag, WidgetTone.Muted),
        ),
    )
    WidgetKind.Runs -> list(
        row("Load images only when needed", "Build · main", 1, WidgetIcon.Sync, WidgetTone.Attention, "In progress", WidgetTone.Attention),
        row("Add dark mode to settings", "Build · dark-mode", 4, WidgetIcon.CheckCircle, WidgetTone.Success, "Success", WidgetTone.Success),
        row("Rewrite the parser", "Tests · parser", 30, WidgetIcon.XCircle, WidgetTone.Danger, "Failure", WidgetTone.Danger),
    )
}

private fun contributions(): WidgetContributions {
    val random = Random(5)
    val weeks = List(53) { week ->
        (0..6).joinToString("") { day -> if (week == 52 && day > 3) "-" else "${(random.nextInt(8) - 2).coerceIn(0, 4)}" }
    }
    return WidgetContributions(total = 1482, today = 4, streak = 23, longestStreak = 41, weeks = weeks)
}
