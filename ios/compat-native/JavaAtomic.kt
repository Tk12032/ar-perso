@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package java.util.concurrent.atomic

import kotlin.concurrent.AtomicInt

class AtomicInteger(initial: Int) {
    private val value = AtomicInt(initial)
    fun get() = value.value
    fun updateAndGet(change: (Int) -> Int): Int {
        while (true) {
            val old = value.value
            val new = change(old)
            if (value.compareAndSet(old, new)) return new
        }
    }
}
