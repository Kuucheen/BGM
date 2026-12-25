package io.github.kuucheen.bettergithub.core.data

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import io.github.kuucheen.bettergithub.core.network.GitHubHost
import io.github.kuucheen.bettergithub.core.network.Session
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class AndroidFileActions(private val context: Context, private val sessions: SessionProvider) : FileActions {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun download(url: String, fileName: String, accept: String?) {
        val session = sessions.current()
        val name = safeFileName(fileName)
        scope.launch {
            try {
                if (session.host.serves(url)) fetch(url, name, accept, session) else enqueue(url, name)
            } catch (_: Exception) {
                // Besides IOException, the download manager and the media store throw exceptions of all kinds.
                show("Couldn't download $name")
            }
        }
    }

    /**
     * Downloads what needs the token without the download manager. That one would keep the token in a database of the
     * system and send it along to every host it is redirected to. Large files, such as archives and release assets, are
     * answered with a redirect to a signed address elsewhere. Only that is handed over.
     */
    private fun fetch(url: String, fileName: String, accept: String?, session: Session) {
        var address = url
        repeat(MAX_REDIRECTS) {
            val connection = URL(address).openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = TIMEOUT_MILLIS
                connection.readTimeout = TIMEOUT_MILLIS
                if (accept != null) connection.setRequestProperty("Accept", accept)
                if (session.token != null) connection.setRequestProperty("Authorization", "Bearer ${session.token}")
                val target = when (connection.responseCode) {
                    in 200..299 -> {
                        write(fileName, mimeTypeOf(fileName)) { output -> connection.inputStream.use { it.copyTo(output) } }
                        return show(savedMessage(fileName))
                    }
                    in 300..399 -> connection.getHeaderField("Location")
                    else -> null
                } ?: throw IOException("HTTP ${connection.responseCode}")
                address = URL(URL(address), target).toString()
            } finally {
                connection.disconnect()
            }
            if (!session.host.serves(address)) return enqueue(address, fileName)
        }
        throw IOException("Too many redirects")
    }

    /** Compares everything up to the port, so that the token is never sent unencrypted or to another server. */
    private fun GitHubHost.serves(url: String): Boolean = Uri.parse(url).origin == Uri.parse(apiUrl).origin

    private val Uri.origin get() = Triple(scheme?.lowercase(), host?.lowercase(), port)

    private fun enqueue(url: String, fileName: String) {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(fileName)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        // The name becomes part of an address, where characters such as # have a meaning.
        val path = Uri.encode(fileName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, path)
        } else {
            request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, path)
        }
        context.getSystemService(DownloadManager::class.java).enqueue(request)
    }

    override suspend fun save(bytes: ByteArray, fileName: String, mimeType: String): String = withContext(Dispatchers.IO) {
        val name = safeFileName(fileName)
        try {
            write(name, mimeType) { it.write(bytes) }
            savedMessage(name)
        } catch (_: Exception) {
            "Couldn't save $name"
        }
    }

    private fun write(fileName: String, mimeType: String, content: (OutputStream) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName).outputStream().use(content)
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            // Hidden from other apps until it is complete.
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("No entry for $fileName")
        try {
            (resolver.openOutputStream(uri) ?: throw IOException("No access to $fileName")).use(content)
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    /** Android appends another extension when the type doesn't fit to the one of the name. */
    private fun mimeTypeOf(fileName: String): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(fileName.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"

    private fun savedMessage(fileName: String) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) "Saved $fileName to Downloads" else "Saved $fileName"

    private fun show(message: String) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, message, Toast.LENGTH_LONG).show() }
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        const val TIMEOUT_MILLIS = 30_000
    }
}
