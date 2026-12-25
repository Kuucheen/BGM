package io.github.kuucheen.bettergithub.feature.code.file

import androidx.compose.material3.Text
import androidx.compose.runtime.Immutable
import io.github.kuucheen.bettergithub.core.network.GitHubException
import kotlin.io.encoding.Base64
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

sealed interface NotebookCell {
    /** [html] is null until GitHub has rendered it. */
    data class Markdown(val source: String, val html: String? = null) : NotebookCell

    data class Code(val source: String, val count: Int?, val outputs: List<NotebookOutput>) : NotebookCell
}

sealed interface NotebookOutput {
    data class Text(val text: String) : NotebookOutput

    class Image(val bytes: ByteArray) : NotebookOutput
}

/** A Jupyter notebook. The API doesn't render those, so the app reads them itself. */
@Immutable
data class Notebook(val language: String, val cells: List<NotebookCell>)

private const val LONGEST_OUTPUT = 20_000
private const val BOUNDARY = "notebook-cell-boundary"
private val boundaryHtml = Regex("<p[^>]*>$BOUNDARY</p>")
private val ansiCodes = Regex("\u001B\\[[0-9;]*m")

fun parseNotebook(json: String): Notebook {
    val root = try {
        Json.parseToJsonElement(json) as? JsonObject
    } catch (_: SerializationException) {
        null
    } ?: throw GitHubException.Unexpected("This notebook is damaged. Switch to the code to see what is in it.")
    val language = (root["metadata"].child("language_info").child("name") as? JsonPrimitive)?.contentOrNull ?: "python"
    val cells = (root["cells"] as? JsonArray).orEmpty().mapNotNull { cell ->
        val source = cell.child("source").text()
        when ((cell.child("cell_type") as? JsonPrimitive)?.contentOrNull) {
            "markdown" -> NotebookCell.Markdown(source)
            "code" -> NotebookCell.Code(source, (cell.child("execution_count") as? JsonPrimitive)?.intOrNull, cell.outputs())
            else -> null
        }
    }
    return Notebook(language, cells)
}

/** Has all Markdown cells rendered with a single request. */
suspend fun Notebook.withRenderedMarkdown(render: suspend (String) -> String): Notebook {
    val sources = cells.filterIsInstance<NotebookCell.Markdown>().map { it.source }
    if (sources.isEmpty()) return this
    val rendered = try {
        render(sources.joinToString("\n\n$BOUNDARY\n\n"))
    } catch (_: GitHubException.Validation) {
        // GitHub renders at most 400 KB.
        return this
    }
    val parts = rendered.split(boundaryHtml)
    // A code block nobody closed swallows the boundaries. The source is still readable then.
    if (parts.size != sources.size) return this
    val html = parts.iterator()
    return copy(cells = cells.map { if (it is NotebookCell.Markdown) it.copy(html = html.next()) else it })
}

/** Programs print logs of any length, which can't be laid out at once. */
private fun String.shortened() = if (length <= LONGEST_OUTPUT) this else take(LONGEST_OUTPUT) + "\n… The rest is too long to show here."

private fun JsonElement?.child(name: String): JsonElement? = (this as? JsonObject)?.get(name)

/** Notebooks store text as one string or as a list of lines. */
private fun JsonElement?.text(): String = when (this) {
    is JsonArray -> joinToString("") { (it as? JsonPrimitive)?.contentOrNull.orEmpty() }
    is JsonPrimitive -> contentOrNull.orEmpty()
    else -> ""
}

private fun JsonElement.outputs(): List<NotebookOutput> = (child("outputs") as? JsonArray).orEmpty().mapNotNull { output ->
    val data = output.child("data")
    val image = data.child("image/png") ?: data.child("image/jpeg")
    val text = when {
        output.child("traceback") != null -> (output.child("traceback") as? JsonArray).orEmpty().joinToString("\n") { it.text() }
        data != null -> data.child("text/plain").text()
        else -> output.child("text").text()
    }
    when {
        image != null -> runCatching { NotebookOutput.Image(Base64.Mime.decode(image.text())) }.getOrNull()
        text.isNotBlank() -> NotebookOutput.Text(text.replace(ansiCodes, "").trimEnd().shortened())
        else -> null
    }
}
