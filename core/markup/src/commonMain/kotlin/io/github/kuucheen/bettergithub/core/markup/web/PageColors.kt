package io.github.kuucheen.bettergithub.core.markup.web

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors

/** The variables that GitHub's stylesheet takes its colors from. */
internal fun PrimerColors.toCssVariables(): String = variables().joinToString("") { (name, color) -> "--$name:${color.toCss()};" }

/** `#rrggbbaa` */
internal fun Color.toCss(): String {
    val argb = toArgb().toUInt().toString(16).padStart(8, '0')
    return "#${argb.drop(2)}${argb.take(2)}"
}

private fun PrimerColors.variables(): List<Pair<String, Color>> = listOf(
    "fgColor-default" to foreground.default,
    "fgColor-muted" to foreground.muted,
    "fgColor-accent" to foreground.link,
    "fgColor-success" to foreground.success,
    "fgColor-attention" to foreground.attention,
    "fgColor-danger" to foreground.danger,
    "fgColor-done" to foreground.done,
    "bgColor-default" to background.default,
    "bgColor-muted" to background.muted,
    "bgColor-neutral-muted" to background.neutralMuted,
    "bgColor-attention-muted" to background.attentionMuted,
    "bgColor-danger-muted" to background.dangerMuted,
    "borderColor-default" to border.default,
    "borderColor-muted" to border.muted,
    "borderColor-neutral-muted" to border.neutralMuted,
    "borderColor-accent-emphasis" to border.accentEmphasis,
    "borderColor-success-emphasis" to border.successEmphasis,
    "borderColor-attention-emphasis" to border.attentionEmphasis,
    "borderColor-danger-emphasis" to border.dangerEmphasis,
    "borderColor-done-emphasis" to border.doneEmphasis,
    "focus-outlineColor" to border.accentEmphasis,
    "display-red-fgColor" to display.redFg,
    "display-blue-fgColor" to display.blueFg,
    "display-green-fgColor" to display.greenFg,
    "display-orange-fgColor" to display.orangeFg,
    "display-yellow-fgColor" to display.yellowFg,
    "display-purple-fgColor" to display.purpleFg,
    "display-gray-fgColor" to display.grayFg,
    "app-pressed" to control.transparentPressed,
    "app-button-background" to button.defaultBg,
    "app-button-border" to button.defaultBorder,
) + syntaxVariables().map { (name, color) -> "color-prettylights-syntax-$name" to color }

private fun PrimerColors.syntaxVariables(): List<Pair<String, Color>> = listOf(
    "comment" to syntax.comment,
    "constant" to syntax.constant,
    "constant-other-reference-link" to syntax.constantOtherReferenceLink,
    "entity" to syntax.entity,
    "entity-tag" to syntax.entityTag,
    "keyword" to syntax.keyword,
    "string" to syntax.string,
    "string-regexp" to syntax.stringRegexp,
    "variable" to syntax.variable,
    "storage-modifier-import" to syntax.storageModifierImport,
    "brackethighlighter-angle" to syntax.bracketHighlighterAngle,
    "brackethighlighter-unmatched" to syntax.bracketHighlighterUnmatched,
    "invalid-illegal-text" to syntax.invalidIllegalText,
    "invalid-illegal-bg" to syntax.invalidIllegalBg,
    "carriage-return-text" to syntax.carriageReturnText,
    "carriage-return-bg" to syntax.carriageReturnBg,
    "markup-list" to syntax.markupList,
    "markup-heading" to syntax.markupHeading,
    "markup-italic" to syntax.markupItalic,
    "markup-bold" to syntax.markupBold,
    "markup-deleted-text" to syntax.markupDeletedText,
    "markup-deleted-bg" to syntax.markupDeletedBg,
    "markup-inserted-text" to syntax.markupInsertedText,
    "markup-inserted-bg" to syntax.markupInsertedBg,
    "markup-changed-text" to syntax.markupChangedText,
    "markup-changed-bg" to syntax.markupChangedBg,
    "markup-ignored-text" to syntax.markupIgnoredText,
    "markup-ignored-bg" to syntax.markupIgnoredBg,
    "meta-diff-range" to syntax.metaDiffRange,
    "sublimelinter-gutter-mark" to syntax.sublimeLinterGutterMark,
)
