package io.github.kuucheen.bettergithub.feature.code.file

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** What the reader of a file has chosen. Survives going to another screen and back. */
@Stable
class FileViewState(val code: LazyListState, preview: Boolean, lines: IntRange?, dialog: FileDialog? = null) {
    var preview by mutableStateOf(preview)
    var selectedLines by mutableStateOf(lines)
    var finding by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
    var currentMatch by mutableIntStateOf(0)
    var dialog by mutableStateOf(dialog)

    fun startFinding() {
        // Only the source can be searched.
        preview = false
        finding = true
    }

    fun stopFinding() {
        finding = false
        query = ""
        currentMatch = 0
    }
}

enum class FileDialog { Symbols, Contributors, Delete }

@Composable
fun rememberFileViewState(lines: IntRange?, startsWithPreview: Boolean): FileViewState {
    val code = rememberLazyListState()
    val saver = listSaver<FileViewState, Int>(
        save = { listOf(if (it.preview) 1 else 0, it.selectedLines?.first ?: 0, it.selectedLines?.last ?: 0, it.dialog?.ordinal ?: -1) },
        restore = { (preview, first, last, dialog) ->
            FileViewState(code, preview == 1, if (first > 0) first..last else null, FileDialog.entries.getOrNull(dialog))
        },
    )
    return rememberSaveable(saver = saver) { FileViewState(code, startsWithPreview, lines) }
}
