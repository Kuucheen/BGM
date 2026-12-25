package io.github.kuucheen.bettergithub.core.data

import io.github.kuucheen.bettergithub.core.network.Session
import io.ktor.http.Url
import platform.Foundation.NSError
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.NSURLSessionDownloadDelegateProtocol
import platform.Foundation.NSURLSessionDownloadTask
import platform.Foundation.NSURLSessionTask
import platform.Foundation.setValue
import platform.darwin.NSObject

/**
 * Loads one file without keeping it in memory. [onDone] receives the path of a file that is deleted afterwards, or null if
 * something went wrong. Large files, such as archives and release assets, are answered with a redirect to a signed address
 * elsewhere, which must not get the token.
 */
internal class Download(
    private val session: Session,
    private val accept: String?,
    private val onDone: (path: String?) -> Unit,
) : NSObject(), NSURLSessionDownloadDelegateProtocol {
    private var isDone = false

    fun start(url: String) {
        val address = NSURL.URLWithString(url) ?: return onDone(null)
        // Not a background session, because those follow redirects without asking.
        val network = NSURLSession.sessionWithConfiguration(
            NSURLSessionConfiguration.ephemeralSessionConfiguration,
            delegate = this,
            delegateQueue = NSOperationQueue.mainQueue,
        )
        network.downloadTaskWithRequest(request(address)).resume()
        network.finishTasksAndInvalidate()
    }

    private fun request(address: NSURL): NSURLRequest = NSMutableURLRequest(uRL = address).apply {
        if (!isGitHub(address)) return@apply
        accept?.let { setValue(it, forHTTPHeaderField = "Accept") }
        session.token?.let { setValue("Bearer $it", forHTTPHeaderField = "Authorization") }
    }

    /** Compares everything up to the port, so that the token is never sent unencrypted or to another server. */
    private fun isGitHub(address: NSURL): Boolean {
        val target = runCatching { Url(address.absoluteString.orEmpty()) }.getOrNull() ?: return false
        val api = Url(session.host.apiUrl)
        return target.protocol == api.protocol && target.host.equals(api.host, ignoreCase = true) && target.port == api.port
    }

    private fun finish(path: String?) {
        if (isDone) return
        isDone = true
        onDone(path)
    }

    override fun URLSession(
        session: NSURLSession,
        task: NSURLSessionTask,
        willPerformHTTPRedirection: NSHTTPURLResponse,
        newRequest: NSURLRequest,
        completionHandler: (NSURLRequest?) -> Unit,
    ) = completionHandler(newRequest.URL?.let(::request))

    override fun URLSession(session: NSURLSession, downloadTask: NSURLSessionDownloadTask, didFinishDownloadingToURL: NSURL) {
        val status = (downloadTask.response as? NSHTTPURLResponse)?.statusCode
        finish(didFinishDownloadingToURL.path.takeIf { status in 200L..299L })
    }

    override fun URLSession(session: NSURLSession, task: NSURLSessionTask, didCompleteWithError: NSError?) = finish(null)
}
