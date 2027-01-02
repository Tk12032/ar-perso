@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package android.net

class Uri private constructor(private val text: String) {
    override fun toString() = text
    companion object { fun fromParts(scheme: String, part: String, fragment: String?) = Uri("$scheme:$part") }
}
