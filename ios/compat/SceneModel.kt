@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package io.github.sceneview.model

import com.leo.arperso.ModelHandle

class ModelInstance(internal val handle: ModelHandle) {
    val materialInstances = handle.materials().map { MaterialInstance(it, handle) }
}

class MaterialInstance(val name: String, private val handle: ModelHandle) {
    fun setParameter(parameter: String, r: Float, g: Float, b: Float, a: Float) {
        if (parameter == "baseColorFactor") handle.setColor(name, r, g, b, a)
    }
}
