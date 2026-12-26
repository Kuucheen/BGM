package io.github.kuucheen.bettergithub.core.markup.web

import androidx.compose.ui.geometry.Size
import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.nodes.Element
import io.github.kuucheen.bettergithub.core.designsystem.generated.PrimerColors
import io.github.kuucheen.bettergithub.core.markup.html.LinkResolver
import kotlin.random.Random

/** Images of private repositories come from here. Nothing on the internet can have this name. */
internal const val REPO_FILE_HOST = "repo-file.invalid"

/**
 * Puts [html] from GitHub into a page that looks like github.com, with [isSmall] text if it is on a profile. The page keeps a place
 * free for images whose size is known by [sizeOf] their address.
 */
internal suspend fun buildPage(
    html: String,
    links: LinkResolver,
    colors: PrimerColors,
    parts: PageParts,
    isSmall: Boolean = false,
    sizeOf: (url: String) -> Size? = { null },
): String {
    val content = prepareContent(html, links, sizeOf)
    val key = Random.nextBytes(16).toHexString()
    val formulas = if ("<math-renderer" in content) "<script nonce=\"$key\">${parts.formulas()}</script>" else ""
    val mode = if (colors.isDark) "dark" else "light"
    return """<!DOCTYPE html>
<html lang="en" data-color-mode="$mode"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="${contentPolicy(key)}">
<style>:root{color-scheme:$mode;${colors.toCssVariables()}}${parts.styles}</style>
$formulas<script nonce="$key">${parts.script}</script>
</head><body><article class="markdown-body${if (isSmall) " is-small" else ""}">$content</article></body></html>"""
}

/** Only the app's own scripts may run. GitHub removes others already, so this is a second lock. */
private fun contentPolicy(key: String) = listOf(
    "default-src 'none'",
    "script-src 'nonce-$key'",
    "style-src 'unsafe-inline'",
    "img-src https: http: data:",
    "media-src https:",
    "frame-src https:",
    "form-action 'none'",
    "base-uri 'none'",
).joinToString("; ")

/** Takes the document out of GitHub's answer, makes its addresses absolute and notes the sizes of images for `page.js`. */
internal fun prepareContent(html: String, links: LinkResolver, sizeOf: (url: String) -> Size? = { null }): String {
    val document = Ksoup.parseBodyFragment(html)
    document.outputSettings(Document.OutputSettings().prettyPrint(false))
    val content = document.selectFirst("article.markdown-body") ?: document.body()
    content.select("script, iframe, object, embed").remove()
    // Links have to be compared with the images inside them before those get another address.
    content.select("a[href]").forEach { it.prepareLink(links) }
    content.select("img[src], video[src], source[src]").forEach { it.attr("src", links.image(it.attr("src"))) }
    content.select("source[srcset], img[srcset]").forEach { it.attr("srcset", absoluteSet(it.attr("srcset"), links)) }
    content.select("img, video, source").forEach { element ->
        val size = sizeOf(element.attr("srcset").ifEmpty { element.attr("src") }) ?: return@forEach
        element.attr("data-size", "${size.width}x${size.height}")
    }
    return content.html()
}

/** GitHub links every image to itself, which here means showing it in full. */
private fun Element.prepareLink(links: LinkResolver) {
    val href = attr("href")
    val image = select("img[src]").singleOrNull()
    if (image != null && links.image(href) == links.image(image.attr("src"))) attr("data-opens-image", "")
    if (!href.startsWith("#")) attr("href", links.link(href))
}

/** `a.png 1x, b.png 2x`. Commas can be part of an address too, but not together with a space. */
private fun absoluteSet(set: String, links: LinkResolver): String = set.split(Regex(""",\s+""")).joinToString(", ") { candidate ->
    val parts = candidate.trim().split(Regex("""\s+"""), limit = 2)
    (listOf(links.image(parts.first())) + parts.drop(1)).joinToString(" ")
}
