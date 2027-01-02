@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package java.net

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.darwin.DISPATCH_TIME_FOREVER
import platform.darwin.dispatch_semaphore_create
import platform.darwin.dispatch_semaphore_signal
import platform.darwin.dispatch_semaphore_wait
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

internal class URL(private val spec: String) {
    fun openConnection(): URLConnection = HttpURLConnection(spec)
}

abstract class URLConnection

/** Requête HTTP bloquante (toujours appelée depuis Dispatchers.IO), par-dessus NSURLSession. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class HttpURLConnection internal constructor(private val spec: String) : URLConnection() {
    var requestMethod = "GET"
    var connectTimeout = 0
    var readTimeout = 15_000
    var doOutput = false
    private val headers = mutableMapOf<String, String>()
    private var body: ByteArray? = null
    private var code = 0
    private var text: String? = null

    val outputStream get() = OutputStream { body = it }
    val responseCode: Int get() { send(); return code }
    val inputStream: InputStream get() { send(); return InputStream(text ?: "") }
    val errorStream: InputStream? get() { send(); return text?.let { InputStream(it) } }

    fun setRequestProperty(name: String, value: String) { headers[name] = value }
    fun disconnect() = Unit

    private fun send() {
        if (code != 0) return
        val url = NSURL.URLWithString(spec) ?: throw IOException("Adresse invalide")
        val request = NSMutableURLRequest(uRL = url)
        request.setHTTPMethod(requestMethod)
        request.setTimeoutInterval(readTimeout / 1000.0)
        for ((k, v) in headers) request.setValue(v, forHTTPHeaderField = k)
        body?.let { b ->
            request.setHTTPBody(if (b.isEmpty()) NSData() else b.usePinned { NSData.create(bytes = it.addressOf(0), length = b.size.toULong()) })
        }
        val done = dispatch_semaphore_create(0)
        var failure: String? = null
        NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            if (error != null) failure = error.localizedDescription
            code = (response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 0
            text = data?.let { NSString.create(data = it, encoding = NSUTF8StringEncoding)?.toString() }
            dispatch_semaphore_signal(done)
        }.resume()
        dispatch_semaphore_wait(done, DISPATCH_TIME_FOREVER)
        failure?.let { code = 0; throw IOException(it) }
        if (code == 0) throw IOException("Pas de réponse")
    }
}

object URLEncoder {
    fun encode(text: String, charset: String): String = buildString {
        for (b in text.encodeToByteArray()) {
            val c = (b.toInt() and 0xFF).toChar()
            if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in ".-*_") append(c)
            else append('%').append((b.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
        }
    }
}
