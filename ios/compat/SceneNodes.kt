@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package io.github.sceneview.node

import com.leo.arperso.ModelHandle
import com.leo.arperso.StageHost
import dev.romainguy.kotlin.math.Mat4
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import io.github.sceneview.model.ModelInstance
import kotlin.math.PI
import kotlin.math.atan

abstract class Node

class CameraNode(private val stage: StageHost) : Node() {
    /** Focale « 35 mm », pour un capteur de 24 mm de haut. */
    var focalLength = 28.0
        set(value) {
            field = value
            stage.setVerticalFov(2 * atan(12.0 / value) * 180 / PI)
        }

    /** Le joueur reste à l'origine : seule la rotation compte. */
    var worldTransform = Mat4(
        dev.romainguy.kotlin.math.Float4(1f), dev.romainguy.kotlin.math.Float4(y = 1f),
        dev.romainguy.kotlin.math.Float4(z = 1f), dev.romainguy.kotlin.math.Float4(w = 1f),
    )
        set(t) {
            field = t
            stage.setCamera(t.x.x, t.y.x, t.z.x, t.x.y, t.y.y, t.z.y, t.x.z, t.y.z, t.z.z)
        }
}

class ModelNode(val modelInstance: ModelInstance, autoAnimate: Boolean = true) : Node() {
    private val handle: ModelHandle = modelInstance.handle

    var isVisible = true
        set(value) { if (field != value) handle.setVisible(value); field = value }
    var position = Position()
        set(p) { field = p; handle.setPosition(p.x, p.y, p.z) }
    var rotation = Rotation()
        set(r) { field = r; handle.setRotation(r.x, r.y, r.z) }
    var scale = Scale(1f, 1f, 1f)
        set(s) { field = s; handle.setScale(s.x, s.y, s.z) }

    fun playAnimation(animationName: String, speed: Float = 1f, loop: Boolean = true) = handle.play(animationName, speed, loop)
    fun stopAnimation(animationName: String) = handle.stop(animationName)
}
