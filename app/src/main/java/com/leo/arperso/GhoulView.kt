package com.leo.arperso

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import dev.romainguy.kotlin.math.Float4
import dev.romainguy.kotlin.math.Mat4
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.node.CameraNode
import io.github.sceneview.node.ModelNode
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.tan

/**
 * La créature à l'écran, et rien d'autre : toutes les règles sont dans [Mission].
 * Oriente la caméra 3D comme le téléphone, place la créature là où la mission dit qu'elle est,
 * et signale si elle est dans le cadre du caméscope.
 */
class GhoulView(verticalFovDeg: Double) {
    /** Caméscope en main : seule façon de la voir. */
    @Volatile var footage = false
    /** Rencontre en cours : elle est autour du joueur. */
    @Volatile var present = false
        set(value) {
            if (value && !field) snap = true
            field = value
        }
    @Volatile var phoneHeight = PHONE_HEIGHT_M
    @Volatile var aspect = 9f / 19.5f
    /** Elle est dans le cadre du caméscope en ce moment. */
    @Volatile var framed = false
        private set
    /** Déformation de l'image, 0..1 (redescend toute seule). */
    @Volatile var glitch = 0f
        private set

    @Volatile private var targetX = 0f
    @Volatile private var targetZ = -5f
    @Volatile private var targetMoving = false
    @Volatile private var snap = true
    @Volatile private var passRequested = false
    @Volatile private var tanV = tanHalf(verticalFovDeg)

    private val m = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f) // orientation caméra, ligne par ligne
    private var hasOrientation = false
    private var x = 0f
    private var z = -5f
    private var passTime = -1f
    private var passFromX = 0f
    private var passFromZ = 0f
    private var lastNanos = 0L
    private var currentAnim: String? = null

    fun setFov(verticalDeg: Double) { tanV = tanHalf(verticalDeg) }

    /** Position voulue dans le repère 3D (x à droite, z vers l'arrière). */
    fun setTarget(x: Float, z: Float, moving: Boolean) {
        targetX = x; targetZ = z; targetMoving = moving
    }

    fun disturb(amount: Float) { glitch = maxOf(glitch, amount) }

    /** Elle traverse l'objectif et ressort derrière le joueur. */
    fun passThrough() { passRequested = true; disturb(0.8f) }

    /** Angle de la visée dans le repère 3D (0 = -Z, positif vers la droite), en radians. */
    fun localYaw(): Double {
        val (fx, fz) = forward()
        return atan2(fx.toDouble(), -fz.toDouble())
    }

    /**
     * Où vise le téléphone : direction horizontale (x, z) et angle sous l'horizon (radians),
     * ou null si le téléphone ne vise pas le sol.
     */
    fun aim(): Triple<Float, Float, Float>? {
        if (!hasOrientation) return null
        val down = asin(m[5].coerceIn(-1f, 1f))
        if (down < 0.12f) return null
        val (fx, fz) = forward()
        return Triple(fx, fz, down)
    }

    fun setSensorRotation(r: FloatArray) {
        // Repère capteur (X est, Y nord, Z haut) -> repère 3D (X, Y haut, Z vers le sud).
        for (c in 0..2) {
            m[c] = r[c]
            m[3 + c] = r[6 + c]
            m[6 + c] = -r[3 + c]
        }
        hasOrientation = true
    }

    /** À chaque image affichée. */
    fun update(nanos: Long, ghoul: ModelNode, shadow: ModelNode, camera: CameraNode) {
        val dt = if (lastNanos == 0L) 0f else ((nanos - lastNanos) / 1e9f).coerceIn(0f, 0.1f)
        lastNanos = nanos
        glitch = (glitch - dt * 1.1f).coerceAtLeast(0f)
        if (!hasOrientation) return
        camera.worldTransform = Mat4(
            Float4(m[0], m[3], m[6], 0f),
            Float4(m[1], m[4], m[7], 0f),
            Float4(m[2], m[5], m[8], 0f),
            Float4(0f, 0f, 0f, 1f)
        )
        if (passRequested) {
            passRequested = false
            passTime = 0f
            passFromX = x; passFromZ = z
        }
        if (!present && passTime < 0f) {
            ghoul.isVisible = false
            shadow.isVisible = false
            framed = false
            return
        }

        var facingX = -x
        var facingZ = -z
        if (passTime >= 0f) {
            // Ligne droite à travers l'objectif, sans s'arrêter devant.
            passTime += dt
            val k = (passTime / PASS_SECONDS).coerceAtMost(1f)
            val len = hypot(passFromX, passFromZ).coerceAtLeast(0.5f)
            val endX = -passFromX / len * 3.5f
            val endZ = -passFromZ / len * 3.5f
            x = passFromX + (endX - passFromX) * k
            z = passFromZ + (endZ - passFromZ) * k
            facingX = endX - passFromX
            facingZ = endZ - passFromZ
            if (k >= 1f) passTime = -1f
        } else if (snap) {
            x = targetX; z = targetZ; snap = false
        } else {
            // On rejoint en douceur la position de la mission (mise à jour 10 fois par seconde).
            val k = (dt * 5f).coerceAtMost(1f)
            x += (targetX - x) * k
            z += (targetZ - z) * k
        }
        play(ghoul, if (targetMoving || passTime >= 0f) "Walk" else "Idle")
        framed = footage && inView(x, -phoneHeight + 1.25f, z)

        ghoul.isVisible = footage
        ghoul.position = Position(x, -phoneHeight, z)
        ghoul.rotation = Rotation(0f, Math.toDegrees(atan2(facingX, facingZ).toDouble()).toFloat(), 0f)
        shadow.isVisible = footage
        shadow.position = Position(x, -phoneHeight, z)
    }

    private fun play(ghoul: ModelNode, name: String) {
        if (currentAnim == name) return
        currentAnim?.let { ghoul.stopAnimation(it) }
        ghoul.playAnimation(name, 1f, true)
        currentAnim = name
    }

    private fun forward(): Pair<Float, Float> {
        val fx = -m[2]
        val fz = -m[8]
        val len = hypot(fx, fz)
        return if (len < 0.01f) 0f to -1f else (fx / len) to (fz / len)
    }

    private fun inView(px: Float, py: Float, pz: Float): Boolean {
        val cx = m[0] * px + m[3] * py + m[6] * pz
        val cy = m[1] * px + m[4] * py + m[7] * pz
        val cz = m[2] * px + m[5] * py + m[8] * pz
        if (cz > -0.2f) return false
        return abs(cx) < -cz * tanV * aspect * 0.95f && abs(cy) < -cz * tanV * 0.95f
    }

    private companion object {
        const val PASS_SECONDS = 0.7f
        fun tanHalf(deg: Double) = tan(Math.toRadians(deg / 2.0)).toFloat()
    }
}

/** Teinte la peau de la ghoule. [color] = ARGB. */
fun tintSkin(node: ModelNode, color: Long) {
    fun lin(shift: Int) = Math.pow(((color shr shift) and 0xFF) / 255.0, 2.2).toFloat()
    val r = lin(16); val g = lin(8); val b = lin(0)
    runCatching {
        node.modelInstance.materialInstances.forEach { mi ->
            when (mi.name) {
                "peau" -> mi.setParameter("baseColorFactor", r, g, b, 1f)
                "peau_sombre" -> mi.setParameter("baseColorFactor", r * 0.45f, g * 0.45f, b * 0.45f, 1f)
            }
        }
    }
}

/** Focale « 35 mm » (capteur de 24 mm de haut) correspondant à un champ de vision vertical. */
fun focalLengthFor(verticalFovDeg: Double): Double = 12.0 / tan(Math.toRadians(verticalFovDeg / 2.0))

/** Champ de vision vertical (portrait) de la caméra arrière, en degrés. */
fun backCameraVerticalFovDegrees(context: Context): Double = runCatching {
    val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val id = manager.cameraIdList.first {
        manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
    }
    val chars = manager.getCameraCharacteristics(id)
    val sensor = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)!!
    val focal = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)!!.first()
    Math.toDegrees(2.0 * atan(maxOf(sensor.width, sensor.height) / (2.0 * focal)))
}.getOrDefault(65.0).coerceIn(40.0, 100.0)
