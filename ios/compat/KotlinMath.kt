@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package dev.romainguy.kotlin.math

data class Float3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f)
data class Float4(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f, var w: Float = 0f)

/** Matrice rangée colonne par colonne. */
data class Mat4(val x: Float4, val y: Float4, val z: Float4, val w: Float4)
