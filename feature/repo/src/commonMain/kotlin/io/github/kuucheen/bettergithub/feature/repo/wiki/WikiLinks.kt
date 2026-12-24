package io.github.kuucheen.bettergithub.feature.repo.wiki

import io.github.kuucheen.bettergithub.core.navigation.RepoId

/** `[[Page]]` or `[[Text|Page]]`. Code is matched too, so that it can be left alone. */
private val wikiLink = Regex("""`[^`\n]*`|\[\[([^\[\]|\n]+)(?:\|([^\[\]\n]+))?]]""")
private val fence = Regex("""^\s{0,3}(`{3,}|~{3,})""")
private val relativeAddress = Regex("""\b(href|src)="(?![a-z][a-z0-9+.-]*:|[#/])([^"]+)"""", RegexOption.IGNORE_CASE)
private val imageName = Regex(""".*\.(png|jpe?g|gif|svg|webp)""", RegexOption.IGNORE_CASE)

internal fun rawWikiAddress(repo: RepoId, file: String) = "https://raw.githubusercontent.com/wiki/$repo/$file"

/** The name a page has in addresses: `Getting started` becomes `Getting-started`. */
internal fun wikiPageName(title: String): String = title.trim().replace(' ', '-').replace('/', '-')

internal fun wikiPageTitle(name: String): String = name.replace('-', ' ')

/** Turns the links only wikis have into ordinary Markdown, which is all GitHub's API can render. */
internal fun expandWikiLinks(markdown: String, repo: RepoId): String {
    var openFence: String? = null
    return markdown.lines().joinToString("\n") { line ->
        val marker = fence.find(line)?.groupValues?.get(1)
        val open = openFence
        when {
            open != null -> line.also { if (marker != null && marker.startsWith(open)) openFence = null }
            marker != null -> line.also { openFence = marker }
            else -> line.replace(
                wikiLink,
            ) { match -> match.groups[1]?.let { expand(it.value, match.groups[2]?.value, repo) } ?: match.value }
        }
    }
}

private fun expand(first: String, second: String?, repo: RepoId): String {
    if (imageName.matches(first)) return "![](${rawWikiAddress(repo, first.trim().removePrefix("/"))})"
    val target = second ?: first
    val address = if ("://" in target) target else pageAddress(repo, target)
    return "[${first.trim()}]($address)"
}

private fun pageAddress(repo: RepoId, target: String): String {
    val page = wikiPageName(target.substringBefore('#'))
    val anchor = target.substringAfter('#', "")
    return "https://github.com/$repo/wiki/$page" + if (anchor.isEmpty()) "" else "#$anchor"
}

/** Makes relative links and images in rendered pages absolute. They start in the wiki and not among the repository's files. */
internal fun resolveWikiLinks(html: String, repo: RepoId): String = html.replace(relativeAddress) { match ->
    val (attribute, value) = match.destructured
    val target = value.removePrefix("./").removePrefix("wiki/")
    val address = if (attribute.equals("src", ignoreCase = true)) rawWikiAddress(
        repo, target,
    ) else "https://github.com/$repo/wiki/${target.replaceFirst(".md", "")}"
    "$attribute=\"$address\""
}

/** Names of the pages that [html] links to, in order. GitHub has no list of all pages. */
internal fun linkedPages(html: String, repo: RepoId): List<String> =
    Regex("href=\"(?:https://github\\.com)?/${Regex.escape("$repo")}/wiki/([^\"#?/]+)", RegexOption.IGNORE_CASE)
        .findAll(html).map { it.groupValues[1] }.filterNot { imageName.matches(it) || it.startsWith("_") }.distinct().toList()
