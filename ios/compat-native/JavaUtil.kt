@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package java.util

class Locale private constructor(internal val decimal: Char) {
    companion object { val FRANCE = Locale(',') }
}
