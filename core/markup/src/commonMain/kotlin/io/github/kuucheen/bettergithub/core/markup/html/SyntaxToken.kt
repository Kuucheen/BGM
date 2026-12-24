package io.github.kuucheen.bettergithub.core.markup.html

/** The roles GitHub's highlighter marks in code with its `pl-…` classes. */
internal enum class SyntaxToken {
    Comment, Constant, Entity, EntityTag, Keyword, String, Variable, Import, Unmatched, Illegal, CarriageReturn, RegexpEscape,
    MarkupList, MarkupHeading, MarkupItalic, MarkupBold, MarkupDeleted, MarkupInserted, MarkupChanged, MarkupIgnored,
    DiffRange, Bracket, GutterMark, ReferenceLink,
}

/**
 * Translates the classes of a highlighted `span`. The rules come from GitHub's Prettylights style sheet, where some
 * classes mean something else inside strings and regular expressions; [enclosing] are the classes of the spans around it.
 */
internal fun syntaxToken(classes: Set<String>, enclosing: Set<String>): SyntaxToken? {
    val inString = "pl-s" in enclosing
    return when {
        "pl-c" in classes -> SyntaxToken.Comment
        "pl-c1" in classes -> SyntaxToken.Constant
        "pl-e" in classes || "pl-en" in classes -> SyntaxToken.Entity
        "pl-smi" in classes -> SyntaxToken.Import
        "pl-s1" in classes -> if (inString) SyntaxToken.Import else null
        "pl-ent" in classes -> SyntaxToken.EntityTag
        "pl-k" in classes -> SyntaxToken.Keyword
        "pl-s" in classes || "pl-pds" in classes || "pl-sr" in classes -> SyntaxToken.String
        "pl-v" in classes -> if (inString) SyntaxToken.Constant else SyntaxToken.Variable
        "pl-smw" in classes -> SyntaxToken.Variable
        "pl-cce" in classes -> if ("pl-sr" in enclosing) SyntaxToken.RegexpEscape else null
        "pl-bu" in classes -> SyntaxToken.Unmatched
        "pl-ii" in classes -> SyntaxToken.Illegal
        "pl-c2" in classes -> SyntaxToken.CarriageReturn
        "pl-ml" in classes -> SyntaxToken.MarkupList
        "pl-mh" in classes || "pl-ms" in classes -> SyntaxToken.MarkupHeading
        "pl-mi" in classes -> SyntaxToken.MarkupItalic
        "pl-mb" in classes -> SyntaxToken.MarkupBold
        "pl-md" in classes -> SyntaxToken.MarkupDeleted
        "pl-mi1" in classes -> SyntaxToken.MarkupInserted
        "pl-mc" in classes -> SyntaxToken.MarkupChanged
        "pl-mi2" in classes -> SyntaxToken.MarkupIgnored
        "pl-mdr" in classes -> SyntaxToken.DiffRange
        "pl-ba" in classes -> SyntaxToken.Bracket
        "pl-sg" in classes -> SyntaxToken.GutterMark
        "pl-corl" in classes -> SyntaxToken.ReferenceLink
        else -> null
    }
}
