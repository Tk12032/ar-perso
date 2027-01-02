@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package android.graphics

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ImageInfo

object Color {
    fun parseColor(text: String): Int {
        val hex = text.removePrefix("#")
        require(hex.length == 6 || hex.length == 8) { "Unknown color" }
        return (hex.toLong(16) or if (hex.length == 6) 0xFF000000 else 0).toInt()
    }
}

class Bitmap private constructor(val width: Int, val height: Int) {
    enum class Config { ARGB_8888 }

    private val pixels = IntArray(width * height)

    fun setPixels(src: IntArray, offset: Int, stride: Int, x: Int, y: Int, w: Int, h: Int) {
        for (row in 0 until h) for (col in 0 until w) pixels[(y + row) * width + x + col] = src[offset + row * stride + col]
    }

    fun toCompose(): ImageBitmap {
        val bytes = ByteArray(pixels.size * 4)
        pixels.forEachIndexed { i, p ->
            bytes[i * 4] = p.toByte()
            bytes[i * 4 + 1] = (p shr 8).toByte()
            bytes[i * 4 + 2] = (p shr 16).toByte()
            bytes[i * 4 + 3] = (p ushr 24).toByte()
        }
        val skia = org.jetbrains.skia.Bitmap()
        skia.installPixels(ImageInfo(width, height, org.jetbrains.skia.ColorType.BGRA_8888, ColorAlphaType.UNPREMUL), bytes, width * 4)
        return skia.asComposeImageBitmap()
    }

    companion object { fun createBitmap(width: Int, height: Int, config: Config) = Bitmap(width, height) }
}
