@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package com.google.android.filament

import com.leo.arperso.StageHost

class Engine internal constructor(internal val stage: StageHost)

class ColorGrading private constructor(internal val saturation: Float, internal val contrast: Float, internal val exposure: Float) {
    class Builder {
        private var s = 1f
        private var c = 1f
        private var e = 0f
        fun saturation(v: Float) = apply { s = v }
        fun contrast(v: Float) = apply { c = v }
        fun exposure(v: Float) = apply { e = v }
        fun build(engine: Engine) = ColorGrading(s, c, e)
    }
}

class View internal constructor(private val stage: StageHost) {
    enum class QualityLevel { LOW, MEDIUM, HIGH, ULTRA }
    class DynamicResolutionOptions {
        var enabled = false
        var minScale = 1f
        var maxScale = 1f
        var quality = QualityLevel.LOW
    }

    var dynamicResolutionOptions = DynamicResolutionOptions()
        set(value) { field = value; push() }
    var colorGrading: ColorGrading? = null
        set(value) { field = value; push() }

    private fun push() {
        val d = dynamicResolutionOptions
        val g = colorGrading
        stage.setLook(if (d.enabled) d.maxScale else 1f, g?.saturation ?: 1f, g?.contrast ?: 1f, g?.exposure ?: 0f)
    }
}
