@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package android.view

open class View {
    var width = 0
        private set
    var height = 0
        private set
    private val listeners = mutableListOf<(View, Int, Int, Int, Int, Int, Int, Int, Int) -> Unit>()

    fun addOnLayoutChangeListener(listener: (View, Int, Int, Int, Int, Int, Int, Int, Int) -> Unit) {
        listeners += listener
    }

    internal fun layout(w: Int, h: Int) {
        val (ow, oh) = width to height
        width = w; height = h
        listeners.forEach { it(this, 0, 0, w, h, 0, 0, ow, oh) }
    }
}
