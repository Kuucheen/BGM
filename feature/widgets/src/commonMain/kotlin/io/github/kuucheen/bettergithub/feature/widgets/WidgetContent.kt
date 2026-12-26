package io.github.kuucheen.bettergithub.feature.widgets

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The Octicons on widgets, by the name of their pictures. `tools/primer/generate.mjs` writes these for both apps. */
@Serializable
enum class WidgetIcon {
    @SerialName("alert") Alert,
    @SerialName("check-circle") CheckCircle,
    @SerialName("comment-discussion") Discussion,
    @SerialName("dot-fill") Dot,
    @SerialName("eye") Eye,
    @SerialName("flame") Flame,
    @SerialName("git-commit") Commit,
    @SerialName("git-pull-request") PullRequest,
    @SerialName("git-pull-request-draft") PullRequestDraft,
    @SerialName("graph") Graph,
    @SerialName("home") Home,
    @SerialName("inbox") Inbox,
    @SerialName("issue-opened") IssueOpened,
    @SerialName("mail") Mail,
    @SerialName("play") Play,
    @SerialName("plus") Plus,
    @SerialName("repo") Repo,
    @SerialName("repo-forked") Fork,
    @SerialName("rocket") Rocket,
    @SerialName("search") Search,
    @SerialName("shield") Shield,
    @SerialName("skip") Skip,
    @SerialName("star") Star,
    @SerialName("sync") Sync,
    @SerialName("tag") Tag,
    @SerialName("x-circle") XCircle,
}

/** A color by its meaning. [WidgetPalette] says how it looks in the theme the user chose. */
@Serializable
enum class WidgetTone { Default, Muted, Accent, Success, Attention, Danger, Done }

/** An entry of a list. [status] stands in front of [detail] in its own color. Times are seconds since 1970. */
@Serializable
data class WidgetRow(
    val icon: WidgetIcon,
    val tone: WidgetTone,
    val title: String,
    val detail: String,
    val url: String,
    val time: Long? = null,
    val status: String? = null,
    val statusTone: WidgetTone = WidgetTone.Muted,
)

/** A button with a number, or without one. */
@Serializable
data class WidgetTile(val icon: WidgetIcon, val tone: WidgetTone, val title: String, val url: String, val value: String? = null)

/**
 * The contributions of the last year. Each of the [weeks] consists of seven characters from Sunday to Saturday: how dark the square is,
 * from `0` to `4`, or `-` for days that are not part of the year.
 */
@Serializable
data class WidgetContributions(val total: Int, val today: Int, val streak: Int, val longestStreak: Int, val weeks: List<String>)

/**
 * Everything on a widget, in words and numbers that only have to be drawn. The app for iOS passes it to its widgets as a file, so
 * `WidgetContent.swift` has to be able to read it.
 */
@Serializable
data class WidgetContent(
    /** Seconds since 1970. */
    val loadedAt: Long,
    /** How many entries there are on GitHub, which can be more than [rows], such as `7`, `50+` or `1.2k`. */
    val count: String? = null,
    val description: String? = null,
    val rows: List<WidgetRow> = emptyList(),
    val tiles: List<WidgetTile> = emptyList(),
    val contributions: WidgetContributions? = null,
    /** Why there is no content, such as a missing permission. */
    val problem: String? = null,
)

/** Colors as `0xAARRGGBB`. */
@Serializable
data class WidgetPalette(
    val background: Int,
    val tile: Int,
    val tones: Map<WidgetTone, Int>,
    /** From no contributions to the most. */
    val contributions: List<Int>,
)

/** What all widgets have in common. */
@Serializable
data class WidgetSetup(
    /** Null while nobody is signed in. */
    val accountId: String?,
    /** The address of the GitHub host of the account. */
    val webUrl: String,
    /** For the light and the dark mode of the system. Both are the same when the user wants the app to stay light or dark. */
    val light: WidgetPalette,
    val dark: WidgetPalette,
    /** Repositories to offer first when somebody chooses one for a widget. */
    val repositories: List<String> = emptyList(),
)

/** The page a tap on the title opens. */
fun WidgetKey.url(webUrl: String): String = listOfNotNull(webUrl, repository, kind.path.ifEmpty { null }).joinToString("/")
