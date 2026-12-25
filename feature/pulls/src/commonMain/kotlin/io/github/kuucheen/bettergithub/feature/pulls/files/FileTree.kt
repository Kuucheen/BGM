package io.github.kuucheen.bettergithub.feature.pulls.files

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.code.DiffFile

/** A line of the file tree: a folder, or a [file] in it. */
@Immutable
data class TreeRow(val path: String, val name: String, val depth: Int, val file: DiffFile?)

/** Puts changed files into their folders. Folders that only contain another folder share a line with it, as on github.com. */
fun fileTree(files: List<DiffFile>, collapsedFolders: Set<String> = emptySet()): List<TreeRow> {
    val rows = mutableListOf<TreeRow>()
    fun add(files: List<DiffFile>, parent: String, depth: Int) {
        val (inFolders, here) = files.partition { '/' in it.path.removePrefix(parent) }
        inFolders.groupBy { parent + it.path.removePrefix(parent).substringBefore('/') + "/" }.toList().sortedBy { it.first.lowercase() }
            .forEach { (first, content) ->
                val folder = content.sharedFolder(first)
                val path = folder.removeSuffix("/")
                rows += TreeRow(path, path.removePrefix(parent), depth, null)
                if (path !in collapsedFolders) add(content, folder, depth + 1)
            }
        here.sortedBy { it.path.lowercase() }.forEach { rows += TreeRow(it.path, it.path.removePrefix(parent), depth, it) }
    }
    add(files, "", 0)
    return rows
}

/** The deepest folder, at least [folder], that contains all of these files. */
private fun List<DiffFile>.sharedFolder(folder: String): String {
    val next = map { it.path.removePrefix(folder) }
    val name = next.first().substringBefore('/', "")
    return if (name.isNotEmpty() && next.all { it.startsWith("$name/") }) sharedFolder("$folder$name/") else folder
}
