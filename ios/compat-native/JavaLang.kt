@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package com.leo.arperso

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import platform.Foundation.NSDate
import platform.Foundation.NSQualityOfServiceUserInteractive
import platform.Foundation.NSThread
import platform.Foundation.timeIntervalSince1970
import kotlin.math.pow
import kotlin.time.TimeSource
import kotlinx.coroutines.IO as nativeIO

// Ce que le code du jeu reçoit d'office de Java sur Android, et qui n'existe pas en Kotlin sur iPhone.
// Même paquet que le jeu : rien à importer.

internal typealias Volatile = kotlin.concurrent.Volatile

internal object Math {
    const val PI = kotlin.math.PI
    fun toRadians(d: Double) = d / 180.0 * PI
    fun toDegrees(r: Double) = r * 180.0 / PI
    fun floor(x: Double) = kotlin.math.floor(x)
    fun pow(a: Double, b: Double) = a.pow(b)
}

internal object System {
    private val start = TimeSource.Monotonic.markNow()
    fun currentTimeMillis() = (NSDate().timeIntervalSince1970 * 1000).toLong()
    fun nanoTime() = start.elapsedNow().inWholeNanoseconds
}

internal class Thread(private val body: () -> Unit, private val name: String) {
    var priority = 5
    fun start() {
        val t = NSThread { body() }
        t.name = name
        if (priority == MAX_PRIORITY) t.qualityOfService = NSQualityOfServiceUserInteractive
        t.start()
    }

    companion object {
        const val MAX_PRIORITY = 10
        fun sleep(ms: Long) = NSThread.sleepForTimeInterval(ms / 1000.0)
    }
}

/** Les seuls blocs synchronisés du jeu (PlayerTracker) tournent toujours sur le fil principal. */
internal inline fun <R> synchronized(lock: Any, block: () -> R): R = block()

internal val Dispatchers.IO: CoroutineDispatcher get() = Dispatchers.nativeIO

internal fun String.toByteArray() = encodeToByteArray()

internal fun String.format(vararg args: Any?) = formatJava(this, '.', args)
internal fun String.Companion.format(pattern: String, vararg args: Any?) = formatJava(pattern, '.', args)
internal fun String.Companion.format(locale: java.util.Locale, pattern: String, vararg args: Any?) =
    formatJava(pattern, locale.decimal, args)

/** %d %s %f avec largeur, zéros et précision : tout ce que le jeu utilise. */
internal fun formatJava(pattern: String, decimal: Char, args: Array<out Any?>): String {
    var next = 0
    return Regex("%([-0]?)(\\d*)(?:\\.(\\d+))?([dsf%])").replace(pattern) { m ->
        val (flag, width, precision, kind) = m.destructured
        if (kind == "%") return@replace "%"
        val arg = args[next++]
        val text = if (kind == "f") fixed((arg as Number).toDouble(), precision.ifEmpty { "6" }.toInt(), decimal) else arg.toString()
        val w = width.ifEmpty { "0" }.toInt()
        when {
            flag == "-" -> text.padEnd(w)
            flag == "0" && text.startsWith("-") -> "-" + text.drop(1).padStart(w - 1, '0')
            flag == "0" -> text.padStart(w, '0')
            else -> text.padStart(w)
        }
    }
}

private fun fixed(x: Double, digits: Int, decimal: Char): String {
    if (x.isNaN() || x.isInfinite()) return x.toString()
    val scale = 10.0.pow(digits)
    val n = kotlin.math.floor(kotlin.math.abs(x) * scale + 0.5).toLong()
    val s = n.toString().padStart(digits + 1, '0')
    val sign = if (x < 0) "-" else ""
    return if (digits == 0) sign + s else sign + s.dropLast(digits) + decimal + s.takeLast(digits)
}
