package io.github.kuucheen.bettergithub.core.conversation

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kuucheen.bettergithub.core.common.relativeTime
import io.github.kuucheen.bettergithub.core.designsystem.Avatar
import io.github.kuucheen.bettergithub.core.designsystem.IssueLabel
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTheme
import io.github.kuucheen.bettergithub.core.designsystem.PrimerTypography
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors
import io.github.kuucheen.bettergithub.core.navigation.LocalNavigator
import io.github.kuucheen.bettergithub.core.navigation.Navigator
import kotlin.time.Instant

private const val AVATAR = "avatar"

/** `octocat added the bug label 3 days ago`, with everything in it that can be tapped. */
@Composable
internal fun EventLine(actor: ActorUi?, sentence: List<EventText>, time: Instant?, modifier: Modifier = Modifier) {
    val style = PrimerTheme.typography.bodyMedium
    val colors = PrimerTheme.colors
    val typography = PrimerTheme.typography
    val navigator = LocalNavigator.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val text = remember(actor, sentence, time, colors, typography, navigator) {
        EventStyler(colors, typography, navigator).text(actor, sentence, time)
    }
    val inline = remember(actor, sentence, typography, density) { inlineContent(actor, sentence, typography, density, measurer) }
    Text(text, modifier, style = style, color = colors.foreground.muted, inlineContent = inline)
}

private class EventStyler(private val colors: PrimerColors, private val typography: PrimerTypography, private val navigator: Navigator) {
    private val strong = SpanStyle(color = colors.foreground.default, fontWeight = FontWeight.SemiBold)
    private val code = SpanStyle(color = colors.foreground.default, fontFamily = typography.mono, fontSize = typography.codeInline.fontSize)

    fun text(actor: ActorUi?, sentence: List<EventText>, time: Instant?): AnnotatedString = buildAnnotatedString {
        if (actor != null) {
            appendInlineContent(AVATAR, " ")
            append(" ")
            actor(actor)
            append(" ")
        }
        sentence.forEachIndexed { index, part -> part(index, part) }
        if (time != null) append(" ${time.relativeTime()}")
    }

    private fun AnnotatedString.Builder.part(index: Int, part: EventText) {
        when (part) {
            is EventText.Plain -> append(part.text)
            is EventText.Strong -> withStyle(strong) { append(part.text) }
            is EventText.Struck -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(part.text) }
            is EventText.Actor -> actor(part.actor)
            is EventText.Label -> appendInlineContent(labelId(index), part.name)
            is EventText.Branch -> withStyle(code.copy(color = colors.foreground.link, background = colors.background.accentMuted)) {
                append(part.name)
            }
            is EventText.Code ->
                if (part.url == null) {
                    withStyle(code) { append(part.text) }
                } else {
                    link(code, onClick = { navigator.openUrl(part.url) }) { append(part.text) }
                }
            is EventText.Link -> link(strong, onClick = { navigator.openUrl(part.url) }) { append(part.text) }
        }
    }

    private fun AnnotatedString.Builder.actor(actor: ActorUi) = link(strong, onClick = { navigator.openActor(actor) }) {
        append(actor.displayName)
    }

    private fun AnnotatedString.Builder.link(style: SpanStyle, onClick: () -> Unit, content: AnnotatedString.Builder.() -> Unit) =
        withLink(LinkAnnotation.Clickable("link", TextLinkStyles(style)) { onClick() }, content)
}

private fun labelId(index: Int) = "label$index"

private val AVATAR_SIZE = 18.dp
private val LABEL_HEIGHT = 20.dp
private val LABEL_PADDING = 18.dp
private val MAX_LABEL_WIDTH = 220.dp

/** Space inside a text has to be reserved before drawing, so the width of labels is measured first. */
private fun inlineContent(
    actor: ActorUi?,
    sentence: List<EventText>,
    typography: PrimerTypography,
    density: Density,
    measurer: TextMeasurer,
): Map<String, InlineTextContent> = buildMap {
    fun placeholder(width: Dp, height: Dp) = with(density) { Placeholder(width.toSp(), height.toSp(), PlaceholderVerticalAlign.TextCenter) }
    if (actor != null) {
        put(
            AVATAR,
            InlineTextContent(placeholder(AVATAR_SIZE, AVATAR_SIZE)) {
                Avatar(actor.avatarUrl, null, size = AVATAR_SIZE, square = actor.hasSquareAvatar)
            },
        )
    }
    val labelStyle = typography.caption.copy(fontWeight = FontWeight.Medium)
    sentence.forEachIndexed { index, part ->
        if (part is EventText.Label) {
            val textWidth = with(density) { measurer.measure(part.name, labelStyle, maxLines = 1, density = density).size.width.toDp() }
            val width = (textWidth + LABEL_PADDING).coerceAtMost(MAX_LABEL_WIDTH)
            put(labelId(index), InlineTextContent(placeholder(width, LABEL_HEIGHT)) { IssueLabel(part.name, part.color) })
        }
    }
}
