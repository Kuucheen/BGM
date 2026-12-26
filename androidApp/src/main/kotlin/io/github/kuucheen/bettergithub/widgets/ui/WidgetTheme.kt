package io.github.kuucheen.bettergithub.widgets.ui

import androidx.annotation.DrawableRes
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.glance.color.ColorProvider
import androidx.glance.text.FontWeight
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import io.github.kuucheen.bettergithub.R
import io.github.kuucheen.bettergithub.feature.widgets.WidgetIcon
import io.github.kuucheen.bettergithub.feature.widgets.WidgetPalette
import io.github.kuucheen.bettergithub.feature.widgets.WidgetSetup
import io.github.kuucheen.bettergithub.feature.widgets.WidgetTone

/** The colors of a widget. Android itself switches between the light and the dark ones. */
internal class WidgetTheme(private val setup: WidgetSetup) {
    val background = color { background }
    val tile = color { tile }
    val contributions = setup.light.contributions.indices.map { level -> color { contributions[level] } }

    fun tone(tone: WidgetTone) = color { tones.getValue(tone) }

    val title = style(WidgetTone.Default, 14, FontWeight.Medium)
    val body = style(WidgetTone.Default, 14)
    val detail = style(WidgetTone.Muted, 12)
    val number = style(WidgetTone.Default, 18, FontWeight.Bold)
    val smallNumber = style(WidgetTone.Default, 14, FontWeight.Bold)
    val smallDetail = style(WidgetTone.Muted, 11)
    val bigNumber = style(WidgetTone.Default, 34, FontWeight.Bold)

    fun style(tone: WidgetTone, size: Int, weight: FontWeight = FontWeight.Normal) =
        TextStyle(color = tone(tone), fontSize = size.sp, fontWeight = weight)

    private fun color(choose: WidgetPalette.() -> Int): ColorProvider =
        ColorProvider(day = Color(setup.light.choose()), night = Color(setup.dark.choose()))
}

internal val LocalWidgetTheme = staticCompositionLocalOf<WidgetTheme> { error("Only available in a WidgetView") }

@get:DrawableRes
internal val WidgetIcon.drawable: Int
    get() = when (this) {
        WidgetIcon.Alert -> R.drawable.ic_widget_alert
        WidgetIcon.CheckCircle -> R.drawable.ic_widget_check_circle
        WidgetIcon.Discussion -> R.drawable.ic_widget_comment_discussion
        WidgetIcon.Dot -> R.drawable.ic_widget_dot_fill
        WidgetIcon.Eye -> R.drawable.ic_widget_eye
        WidgetIcon.Flame -> R.drawable.ic_widget_flame
        WidgetIcon.Commit -> R.drawable.ic_widget_git_commit
        WidgetIcon.PullRequest -> R.drawable.ic_widget_git_pull_request
        WidgetIcon.PullRequestDraft -> R.drawable.ic_widget_git_pull_request_draft
        WidgetIcon.Graph -> R.drawable.ic_widget_graph
        WidgetIcon.Home -> R.drawable.ic_widget_home
        WidgetIcon.Inbox -> R.drawable.ic_widget_inbox
        WidgetIcon.IssueOpened -> R.drawable.ic_widget_issue_opened
        WidgetIcon.Mail -> R.drawable.ic_widget_mail
        WidgetIcon.Play -> R.drawable.ic_widget_play
        WidgetIcon.Plus -> R.drawable.ic_widget_plus
        WidgetIcon.Repo -> R.drawable.ic_widget_repo
        WidgetIcon.Fork -> R.drawable.ic_widget_repo_forked
        WidgetIcon.Rocket -> R.drawable.ic_widget_rocket
        WidgetIcon.Search -> R.drawable.ic_widget_search
        WidgetIcon.Shield -> R.drawable.ic_widget_shield
        WidgetIcon.Skip -> R.drawable.ic_widget_skip
        WidgetIcon.Star -> R.drawable.ic_widget_star
        WidgetIcon.Sync -> R.drawable.ic_widget_sync
        WidgetIcon.Tag -> R.drawable.ic_widget_tag
        WidgetIcon.XCircle -> R.drawable.ic_widget_x_circle
    }
