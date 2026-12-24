package io.github.kuucheen.bettergithub.core.data

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import io.github.kuucheen.bettergithub.core.network.SessionProvider
import java.io.File
import java.io.IOException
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
        scope.launch {
            val session = sessions.current()
            val isApi = Uri.parse(url).host == Uri.parse(session.host.apiUrl).host
            val target = if (isApi) resolveRedirect(url, accept, session.token) else url
            enqueue(target ?: url, fileName, accept, session.token.takeIf { isApi && target == null })
        }
    }

    /**
     * Private files answer with a redirect to a signed address on another host. The download manager would send the
     * token along to that host, so the redirect is followed here and only the signed address is handed over.
     */
    private fun resolveRedirect(url: String, accept: String?, token: String?): String? = try {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        if (accept != null) connection.setRequestProperty("Accept", accept)
        if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
        try {
            if (connection.responseCode in 300..399) connection.getHeaderField("Location") else null
        } finally {
            connection.disconnect()
        }
    } catch (_: IOException) {
        null
    }

    private fun enqueue(url: String, fileName: String, accept: String?, token: String?) {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(fileName)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        } else {
            request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
        }
        if (accept != null) request.addRequestHeader("Accept", accept)
        if (token != null) request.addRequestHeader("Authorization", "Bearer $token")
        context.getSystemService(DownloadManager::class.java).enqueue(request)
    }

    override suspend fun save(bytes: ByteArray, fileName: String, mimeType: String): String = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext "Couldn't save $fileName"
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
        } else {
            File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName).writeBytes(bytes)
        }
        "Saved $fileName to Downloads"
    }
}
