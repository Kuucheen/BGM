package io.github.kuucheen.bettergithub.feature.repo.overview

import io.github.kuucheen.bettergithub.feature.repo.graphql.RepoDetailsQuery

/** The part of the code written in a language. [color] is null for the languages summed up as `Other`. */
data class LanguageShare(val name: String, val color: String?, val fraction: Float) {
    val percent: String
        get() {
            val tenths = (fraction * 1000 + 0.5f).toInt()
            return "${tenths / 10}.${tenths % 10}%"
        }
}

private const val MAX_LANGUAGES = 6

/** The languages worth naming, largest first, and `Other` for the rest. */
internal fun languageShares(languages: RepoDetailsQuery.Languages?): List<LanguageShare> {
    val total = languages?.totalSize?.takeIf { it > 0 }?.toFloat() ?: return emptyList()
    val shares = languages.edges.orEmpty().filterNotNull().map { LanguageShare(it.node.name, it.node.color, it.size / total) }
    val named = shares.take(MAX_LANGUAGES).filter { it.fraction >= 0.001f }.ifEmpty { shares.take(1) }
    val rest = 1f - named.sumOf { it.fraction.toDouble() }.toFloat()
    return if (rest >= 0.001f) named + LanguageShare("Other", null, rest) else named
}
