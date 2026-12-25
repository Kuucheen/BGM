package io.github.kuucheen.bettergithub.core.markup.html

import io.github.kuucheen.bettergithub.core.navigation.RepoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HtmlParserTest {
    private val links = LinkResolver(RepoId("cli", "cli"), "trunk", "docs")

    private fun parse(html: String) = HtmlParser(links).parse(html)

    private inline fun <reified T : Block> parseOne(html: String): T = assertIs<T>(parse(html).single())

    private fun Block.words(): RichText = when (this) {
        is Block.Paragraph -> assertIs<TextPart.Words>(parts.single()).text
        is Block.Heading -> assertIs<TextPart.Words>(parts.single()).text
        else -> error("$this has no text")
    }

    private fun Block.images(): List<InlineImage> = (this as Block.Paragraph).parts.filterIsInstance<TextPart.Images>().flatMap { it.images }

    private fun RichText.styled(style: InlineStyle) = spans.filter { it.style == style }.map { text.substring(it.start, it.end) }

    @Test
    fun paragraphsCollapseWhiteSpace() {
        val text = parseOne<Block.Paragraph>("<p dir=\"auto\">\n  Two   words<br>\n  next line </p>").words().text
        assertEquals("Two words\nnext line", text)
    }

    @Test
    fun emptyParagraphsDisappear() {
        assertEquals(emptyList(), parse("<p dir=\"auto\"></p>\n<p> \n </p>"))
    }

    @Test
    fun stylesKeepTheirPlace() {
        val text = parseOne<Block.Paragraph>("<p>a <strong>bold <em>both</em></strong> <del>gone</del> H<sub>2</sub>O <kbd>K</kbd></p>").words()
        assertEquals("a bold both gone H2O K", text.text)
        assertEquals(listOf("bold both"), text.styled(InlineStyle.Bold))
        assertEquals(listOf("both"), text.styled(InlineStyle.Italic))
        assertEquals(listOf("gone"), text.styled(InlineStyle.Strikethrough))
        assertEquals(listOf("2"), text.styled(InlineStyle.Subscript))
        assertEquals(listOf("K"), text.styled(InlineStyle.Keyboard))
    }

    @Test
    fun linksLoseTheSpacesAroundThem() {
        val text = parseOne<Block.Paragraph>("<p>see<a href=\"https://example.com\"> this </a>now</p>").words()
        assertEquals("see this now", text.text)
        assertEquals(listOf("this"), text.styled(InlineStyle.Link("https://example.com")))
    }

    @Test
    fun mentionsAreNotOrdinaryLinks() {
        val text = parseOne<Block.Paragraph>("""<p><a class="user-mention notranslate" href="https://github.com/octocat">@octocat</a></p>""").words()
        assertEquals(listOf("@octocat"), text.styled(InlineStyle.Mention("https://github.com/octocat")))
    }

    @Test
    fun inlineCodeKeepsSpacesAndShowsColors() {
        val text = parseOne<Block.Paragraph>(
            """<p><code>a  b</code> <code>#0969DA<span class="ml-1 d-inline-block border circle" style="background-color: #0969DA; height: 8px;"></span></code></p>""",
        ).words()
        assertEquals(listOf("a  b", "#0969DA$OBJECT_CHAR"), text.styled(InlineStyle.Code))
        assertEquals(listOf<InlineObject>(ColorSwatch(0xFF0969DA)), text.objects)
    }

    @Test
    fun headingsTakeTheNameOfTheirPermalink() {
        val heading = parseOne<Block.Heading>(
            """<div class="markdown-heading"><h2 class="heading-element">Getting <code>started</code></h2>
            <a id="user-content-getting-started" class="anchor" href="#getting-started"><svg></svg></a></div>""",
        )
        assertEquals(2, heading.level)
        assertEquals("Getting started", heading.words().text)
        assertEquals(listOf("getting-started"), heading.anchors)
    }

    @Test
    fun namesBeforeATextPointToIt() {
        val blocks = parse("""<p><a name="user-content-usage"></a></p><p>How to use it</p>""")
        assertEquals(listOf("usage"), blocks.single().anchors)
    }

    @Test
    fun alignmentReachesNestedBlocks() {
        val (heading, text) = parse("""<div align="center"><h1>Name</h1><p>Text</p></div>""")
        assertEquals(Align.Center, assertIs<Block.Heading>(heading).align)
        assertEquals(Align.Center, assertIs<Block.Paragraph>(text).align)
    }

    @Test
    fun linksAroundBlocksApplyToTheirText() {
        val heading = parseOne<Block.Heading>("""<a href="https://example.com"><h1>Name</h1></a>""")
        assertEquals(listOf("Name"), heading.words().styled(InlineStyle.Link("https://example.com")))
    }

    @Test
    fun badgesFormOneRow() {
        val images = parseOne<Block.Paragraph>(
            """<p align="center">
              <a href="https://example.com/build"><img alt="build" src="https://camo.githubusercontent.com/a"></a>
              <a href="https://camo.githubusercontent.com/b"><img alt="self" src="https://camo.githubusercontent.com/b"></a>
            </p>""",
        ).images()
        assertEquals(listOf("build", "self"), images.map { it.alt })
        assertEquals("https://example.com/build", images[0].link)
        assertNull(images[1].link, "GitHub links images to themselves, which is not a link worth following")
    }

    @Test
    fun imagesOnTheirOwnLineLeaveTheText() {
        val parts = parseOne<Block.Paragraph>("""<p>Before<br><img src="https://example.com/a.png"><br>After</p>""").parts
        assertEquals("Before", assertIs<TextPart.Words>(parts[0]).text.text)
        assertEquals(1, assertIs<TextPart.Images>(parts[1]).images.size)
        assertEquals("After", assertIs<TextPart.Words>(parts[2]).text.text)
    }

    @Test
    fun imagesInsideALineStayThere() {
        val words = parseOne<Block.Paragraph>("""<p>Click <img src="https://example.com/a.png" width="16"> twice</p>""").words()
        assertEquals("Click $OBJECT_CHAR twice", words.text)
        assertEquals(ImageLength.Pixels(16f), words.images.single().width)
    }

    @Test
    fun imagesGetTheirSizeFromTheirStyle() {
        fun widthOf(style: String) = parseOne<Block.Paragraph>("""<p><img src="a.gif" width="9" style="$style"></p>""").images().single().width
        assertEquals(ImageLength.Pixels(25f), widthOf("width: 25px; max-width: 100%;"))
        assertEquals(ImageLength.Pixels(9f), widthOf("max-width: 100%;"))
    }

    @Test
    fun floatingImagesMoveInFrontOfTheText() {
        val parts = parseOne<Block.Paragraph>("""<p><img src="logo.png" align="right" width="50%"> Text <b>next</b> to it</p>""").parts
        val images = assertIs<TextPart.Images>(parts[0])
        assertEquals(Align.End, images.align)
        assertEquals(ImageLength.Fraction(0.5f), images.images.single().width)
        val words = assertIs<TextPart.Words>(parts[1]).text
        assertEquals("Text next to it", words.text)
        assertEquals(listOf("next"), words.styled(InlineStyle.Bold))
    }

    @Test
    fun picturesHaveOneImagePerTheme() {
        val image = parseOne<Block.Paragraph>(
            """<themed-picture><picture>
              <source media="(prefers-color-scheme: dark)" srcset="https://example.com/dark.png 1x, https://example.com/dark2.png 2x">
              <img alt="Logo" src="https://example.com/light.png">
            </picture></themed-picture>""",
        ).images().single()
        assertEquals("https://example.com/light.png", image.lightUrl)
        assertEquals("https://example.com/dark.png", image.darkUrl)
    }

    @Test
    fun imagesCanBelongToOneTheme() {
        val image = parseOne<Block.Paragraph>("""<p><img src="https://example.com/a.png#gh-dark-mode-only"></p>""").images().single()
        assertNull(image.lightUrl)
        assertEquals("https://example.com/a.png#gh-dark-mode-only", image.darkUrl)
    }

    @Test
    fun relativeImagesComeFromTheRepository() {
        val image = parseOne<Block.Paragraph>("""<p><a href="../logo.png"><img src="../logo.png"></a></p>""").images().single()
        assertEquals("https://raw.githubusercontent.com/cli/cli/trunk/logo.png", image.lightUrl)
        assertNull(image.link)
    }

    @Test
    fun nestedLists() {
        val list = parseOne<Block.Items>("<ul><li>one</li><li>two\n<ol><li>a</li><li>b<ul><li>deep</li></ul></li></ol></li></ul>")
        assertEquals(ListMarker.Bullet(0), list.items[0].marker)
        assertEquals("two", list.items[1].blocks[0].words().text)
        val inner = assertIs<Block.Items>(list.items[1].blocks[1])
        assertEquals(listOf<ListMarker>(ListMarker.Number("i."), ListMarker.Number("ii.")), inner.items.map { it.marker })
        assertEquals(ListMarker.Bullet(2), assertIs<Block.Items>(inner.items[1].blocks[1]).items.single().marker)
    }

    @Test
    fun orderedListsStartAnywhere() {
        val list = parseOne<Block.Items>("""<ol start="9"><li><p>nine</p></li><li><p>ten</p><p>more</p></li></ol>""")
        assertEquals(listOf<ListMarker>(ListMarker.Number("9."), ListMarker.Number("10.")), list.items.map { it.marker })
        assertTrue(list.isLoose)
        assertEquals(2, list.items[1].blocks.size)
    }

    @Test
    fun tasksAreCountedThroughTheWholeDocument() {
        val blocks = parse(
            """<ul class="contains-task-list">
              <li class="task-list-item"><input type="checkbox" class="task-list-item-checkbox"> open
                <ul><li class="task-list-item"><input type="checkbox" checked=""> nested</li></ul></li>
              <li>no task</li>
            </ul>
            <ul><li class="task-list-item"><p><input type="checkbox" checked=""> loose</p></li></ul>""",
        )
        val first = assertIs<Block.Items>(blocks[0])
        assertEquals(ListMarker.Task(0, false), first.items[0].marker)
        assertEquals("open", first.items[0].blocks[0].words().text)
        assertEquals(ListMarker.Task(1, true), assertIs<Block.Items>(first.items[0].blocks[1]).items.single().marker)
        assertEquals(ListMarker.Bullet(0), first.items[1].marker)
        assertEquals(ListMarker.Task(2, true), assertIs<Block.Items>(blocks[1]).items.single().marker)
    }

    @Test
    fun codeKeepsItsHighlighting() {
        val code = parseOne<Block.Code>(
            """<div class="highlight highlight-source-js"><pre><span class="pl-k">const</span> a <span class="pl-c1">=</span> <span class="pl-s">`x <span class="pl-s1">y</span>`</span>
	tab
</pre></div>""",
        )
        assertEquals("const a = `x y`\n    tab", code.text.text)
        assertEquals("const a = `x y`\n\ttab", code.source)
        assertEquals(listOf("const"), code.text.styled(InlineStyle.Syntax(SyntaxToken.Keyword)))
        assertEquals(listOf("y"), code.text.styled(InlineStyle.Syntax(SyntaxToken.Import)))
        val styles = code.text.spans.map { it.style }
        assertTrue(styles.indexOf(InlineStyle.Syntax(SyntaxToken.String)) < styles.indexOf(InlineStyle.Syntax(SyntaxToken.Import)), "inner styles win")
    }

    @Test
    fun alertsDropTheirIcon() {
        val alert = parseOne<Block.Alert>(
            """<div class="markdown-alert markdown-alert-warning"><p class="markdown-alert-title"><svg><path></path></svg>Warning</p><p>Careful</p></div>""",
        )
        assertEquals(AlertKind.Warning, alert.kind)
        assertEquals("Warning", alert.title)
        assertEquals("Careful", alert.blocks.single().words().text)
    }

    @Test
    fun tablesKnowTheirColumns() {
        val table = parseOne<Block.Table>(
            """<markdown-accessiblity-table><table>
              <thead><tr><th align="left">A</th><th>B</th><th align="right">C</th></tr></thead>
              <tbody><tr><td rowspan="2">1</td><td colspan="2">2</td></tr><tr><td>3</td><td align="center">4</td></tr></tbody>
            </table></markdown-accessiblity-table>""",
        ).table
        assertEquals(3, table.columnCount)
        assertEquals(listOf(true, false, false), table.rows.map { it.isHeader })
        assertEquals(listOf(Align.Start, Align.Center, Align.End), table.rows[0].cells.map { it.align })
        assertEquals(listOf(0 to 1, 1 to 2), table.rows[1].cells.map { it.column to it.columnSpan })
        assertEquals(listOf(1, 2), table.rows[2].cells.map { it.column })
    }

    @Test
    fun detailsSeparateTheirSummary() {
        val details = parseOne<Block.Details>("<details open=\"\"><summary>More <b>here</b></summary>\n<p>Hidden</p></details>")
        assertEquals("More here", details.summary.single().words().text)
        assertEquals("Hidden", details.blocks.single().words().text)
        assertTrue(details.isOpen)
    }

    @Test
    fun uploadedVideosAreNotDetails() {
        val video = parseOne<Block.Video>(
            """<details open="" class="details-reset border rounded-2"><summary><svg></svg><span class="m-1">cap.mov</span></summary>
            <video src="https://example.com/1.mov?jwt=x" controls="controls"></video></details>""",
        )
        assertEquals("cap.mov", video.name)
        assertEquals("https://example.com/1.mov?jwt=x", video.url)
    }

    @Test
    fun drawingsAndFormulasKeepTheirSource() {
        val (diagram, formula, text) = parse(
            """<section class="js-render-needs-enrichment" data-type="mermaid"><div><pre lang="mermaid">graph TD;
A--&gt;B;
</pre></div><span class="js-render-enrichment-loader"><span class="sr-only">Loading</span></span></section>
            <p><math-renderer class="js-display-math">$$
\sqrt{x}
$$</math-renderer></p>
            <p>Inline <math-renderer class="js-inline-math">${'$'}a^2$</math-renderer>.</p>""",
        )
        assertEquals("graph TD;\nA-->B;", assertIs<Block.Drawing>(diagram).source)
        assertEquals("mermaid", diagram.kind)
        assertEquals("\\sqrt{x}", assertIs<Block.Drawing>(formula).source)
        assertEquals(listOf("a^2"), text.words().styled(InlineStyle.Math))
    }

    @Test
    fun footnotes() {
        val (text, notes) = parse(
            """<p>Text<sup><a href="#user-content-fn-1-ab" id="user-content-fnref-1-ab" data-footnote-ref="">1</a></sup></p>
            <section data-footnotes="" class="footnotes"><h2 id="footnote-label" class="sr-only">Footnotes</h2><ol>
            <li id="user-content-fn-1-ab"><p>Note. <a href="#user-content-fnref-1-ab" class="data-footnote-backref">↩</a></p></li></ol></section>""",
        )
        assertEquals("Text[1]", text.words().text)
        assertEquals(listOf("[1]"), text.words().styled(InlineStyle.Link("#fn-1-ab")))
        assertEquals(listOf("fnref-1-ab"), text.anchors)
        assertEquals(listOf("fn-1-ab"), assertIs<Block.Footnotes>(notes).allAnchors())
    }

    @Test
    fun suggestedChanges() {
        val lines = parseOne<Block.SuggestedChange>(
            """<div class="my-2 border js-suggested-changes-blob"><div>Suggested change</div><div class="blob-wrapper"><table><tbody>
            <tr><td class="blob-num"></td><td class="blob-code-inner blob-code-deletion">  <span class="pl-c1 x x-first x-last">is</span>()</td></tr>
            <tr><td class="blob-num"></td><td class="blob-code-inner blob-code-addition">  where()</td></tr></tbody></table></div></div>""",
        ).lines
        assertEquals(listOf(false to "  is()", true to "  where()"), lines.map { it.isAddition to it.text.text })
        assertEquals(listOf("is"), lines[0].text.styled(InlineStyle.ChangedWord))
    }

    @Test
    fun excerptsFromFiles() {
        val snippet = parseOne<Block.Snippet>(
            """<div class="Box Box--condensed my-2"><div class="Box-header f6"><p><a href="https://github.com/a/b/blob/1/C.kt#L2-L3">b/C.kt</a></p>
            <p class="color-fg-muted">Lines 2 to 3 in <a href="/a/b/commit/1">1</a></p></div>
            <div class="Box-body blob-wrapper blob-wrapper-embedded data"><table><tbody>
            <tr><td class="blob-num" data-line-number="2"></td><td class="blob-code"> if (x) </td></tr>
            <tr><td class="blob-num" data-line-number="3"></td><td class="blob-code">}</td></tr></tbody></table></div></div>""",
        )
        assertEquals("b/C.kt", snippet.title)
        assertEquals("Lines 2 to 3 in 1", snippet.subtitle)
        assertEquals(listOf("2" to " if (x) ", "3" to "}"), snippet.lines.map { it.number to it.text.text })
    }

    @Test
    fun emailsKeepTheirLines() {
        val (reply, quoted) = parse(
            """<div class="email-fragment">Hello
World</div>
<span class="email-hidden-toggle"><a href="#">…</a></span><div class="email-hidden-reply"><div class="email-quoted-reply">On Monday wrote:
 Hi</div></div>""",
        )
        assertEquals("Hello\nWorld", reply.words().text)
        assertEquals("On Monday wrote:\n Hi", assertIs<Block.QuotedEmail>(quoted).blocks.single().words().text)
    }

    @Test
    fun definitionLists() {
        val entry = parseOne<Block.Definitions>("<dl><dt>Term</dt><dd>One</dd><dd>Two</dd></dl>").entries.single()
        assertEquals("Term", entry.term.single().words().text)
        assertEquals(listOf("One", "Two"), entry.descriptions.map { it.single().words().text })
    }

    @Test
    fun customEmojiAreInline() {
        val words = parseOne<Block.Paragraph>("""<p><img class="emoji" alt=":octocat:" src="https://example.com/octocat.png" height="20" width="20"></p>""").words()
        assertNotNull(words.images.singleOrNull { it.isEmoji })
        assertEquals(":octocat:", words.plainText)
    }
}
