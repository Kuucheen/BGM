package io.github.kuucheen.bettergithub.feature.code.shared

import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.common.encodePath
import io.github.kuucheen.bettergithub.core.navigation.RepoId

/** A file or folder in one state of a repository. A null [ref] means the default branch, an empty [path] the root. */
@Immutable
data class Location(val repo: RepoId, val ref: String?, val path: String = "") {
    val name: String get() = path.substringAfterLast('/')

    /** What Git calls the commit at [ref]. Tags are followed to the commit they point at. */
    val commitExpression: String get() = "${ref ?: "HEAD"}^{commit}"

    /** What Git calls the file or folder itself. */
    val objectExpression: String get() = "${ref ?: "HEAD"}:$path"
}

/** Where the REST API keeps the file or folder. The ref is a separate parameter. */
fun Location.contentsPath(): String = "repos/$repo/contents/${path.encodePath()}"

/** `src/main` for `src/main/App.kt`, and nothing for files in the root. */
fun String.parentPath(): String = substringBeforeLast('/', "")

fun joinPath(folder: String, name: String): String = if (folder.isEmpty()) name else "$folder/$name"

/** True for a full commit hash, which github.com shows shortened. */
fun isSha(ref: String): Boolean = ref.length == 40 && ref.all { it in '0'..'9' || it in 'a'..'f' }

fun shortRef(ref: String): String = if (isSha(ref)) ref.take(7) else ref
