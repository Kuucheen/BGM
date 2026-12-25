package io.github.kuucheen.bettergithub.core.data

import io.github.kuucheen.bettergithub.core.network.SessionProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleDefault
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert

/** Puts files into [folder], which the Files app shows as the folder of this app. */
internal class IosFileActions(private val folder: Path, private val sessions: SessionProvider) : FileActions {
    private val files = FileSystem.SYSTEM

    override fun download(url: String, fileName: String, accept: String?) {
        val name = safeFileName(fileName)
        Download(sessions.current(), accept) { loaded ->
            val target = freePath(name)
            try {
                // The system deletes the original right after this.
                files.atomicMove(loaded?.toPath() ?: throw IOException("Nothing was loaded"), target)
                present(UIActivityViewController(listOf(NSURL.fileURLWithPath("$target")), null))
            } catch (_: IOException) {
                show("Couldn't download $name")
            }
        }.start(url)
    }

    override suspend fun save(bytes: ByteArray, fileName: String, mimeType: String): String = withContext(Dispatchers.IO) {
        val target = freePath(safeFileName(fileName))
        try {
            files.write(target) { write(bytes) }
            "Saved ${target.name} to Files"
        } catch (_: IOException) {
            "Couldn't save ${target.name}"
        }
    }

    /** `notes.txt`, or `notes (2).txt` if that exists already. */
    private fun freePath(name: String): Path {
        val base = name.substringBeforeLast('.')
        val extension = name.drop(base.length)
        val names = sequenceOf(name) + generateSequence(2) { it + 1 }.map { "$base ($it)$extension" }
        return names.map { folder / it }.first { !files.exists(it) }
    }

    private fun show(message: String) {
        val alert = UIAlertController.alertControllerWithTitle(message, null, UIAlertControllerStyleAlert)
        alert.addAction(UIAlertAction.actionWithTitle("OK", UIAlertActionStyleDefault, null))
        present(alert)
    }
}
