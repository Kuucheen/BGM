package io.github.kuucheen.bettergithub.feature.code.file


/** How a file is shown, decided by its name as on github.com. */
enum class FileKind(val hasPreview: Boolean = false) {
    Source,
    Markup(hasPreview = true),
    Notebook(hasPreview = true),
    Table(hasPreview = true),
    Svg(hasPreview = true),
    Image,
}

private val markup = setOf(
    "md", "markdown", "mdown", "mdwn", "mkd", "mkdn", "mkdown", "ronn", "livemd", "scd", "rst", "adoc", "asciidoc", "asc",
    "textile", "org", "rdoc", "creole", "mediawiki", "wiki", "pod",
)
private val images = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp", "ico", "avif", "heic")

fun fileExtension(name: String): String = name.substringAfterLast('.', "").lowercase()

fun fileKind(name: String): FileKind = when (fileExtension(name)) {
    in markup -> FileKind.Markup
    in images -> FileKind.Image
    "ipynb" -> FileKind.Notebook
    "csv", "tsv" -> FileKind.Table
    "svg" -> FileKind.Svg
    else -> FileKind.Source
}
