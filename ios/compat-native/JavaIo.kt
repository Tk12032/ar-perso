@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package java.io

open class IOException(message: String? = null) : Exception(message)

class OutputStream internal constructor(private val sink: (ByteArray) -> Unit) : AutoCloseable {
    fun write(bytes: ByteArray) = sink(bytes)
    override fun close() = Unit
}

class InputStream internal constructor(private val text: String) {
    fun bufferedReader() = BufferedReader(text)
}

class BufferedReader internal constructor(private val text: String) : AutoCloseable {
    fun readText() = text
    override fun close() = Unit
}
