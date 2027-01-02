package com.leo.arperso

/**
 * Ce que l'iPhone fournit au jeu : caméra, scène 3D, capteurs, GPS, carte. Implémenté en Swift (app/Sources).
 * Le reste de `compat/` donne à ces services la forme des classes Android que le code du jeu utilise.
 */
interface Platform {
    /** [name] : constante de android.Manifest.permission. */
    fun hasPermission(name: String): Boolean
    fun requestPermission(name: String, answer: PermissionAnswer)
    fun openSettings()
    fun vibrate(ms: Int)
    fun startLocation(sink: LocationSink)
    fun stopLocation()
    /** Écart entre nord magnétique et nord géographique, en degrés. */
    fun declination(): Double
    fun startMotion(sink: MotionSink)
    fun stopMotion()
    /** Champ de vision vertical de la caméra arrière, téléphone debout, en degrés. */
    fun cameraVerticalFov(): Double
    fun createStage(): StageHost
    fun createMap(listener: MapListener): MapHost

    companion object {
        lateinit var current: Platform
    }
}

interface PermissionAnswer { fun done(granted: Boolean) }
interface LocationSink { fun onLocation(lat: Double, lon: Double, accuracyM: Float) }

interface MotionSink {
    /**
     * Environ 100 fois par seconde. m.. : rotation du repère du téléphone vers le monde (Z vers le haut), ligne par ligne,
     * sans boussole. [northOffset] : rotation à ajouter autour de Z pour que Y vise le nord magnétique (radians, NaN = inconnue).
     * a. : accélération sans la gravité, en m/s².
     */
    fun onMotion(
        m0: Float, m1: Float, m2: Float, m3: Float, m4: Float, m5: Float, m6: Float, m7: Float, m8: Float,
        northOffset: Float, ax: Float, ay: Float, az: Float,
    )
}

interface FrameListener { fun onFrame(nanos: Long) }

/** Caméra du téléphone et créature 3D, empilées dans une seule vue. */
interface StageHost {
    val view: Any
    fun loadModel(path: String): ModelHandle
    fun setFrameListener(listener: FrameListener?)
    /** Rotation de la caméra 3D, ligne par ligne. */
    fun setCamera(m0: Float, m1: Float, m2: Float, m3: Float, m4: Float, m5: Float, m6: Float, m7: Float, m8: Float)
    fun setVerticalFov(degrees: Double)
    fun setLook(resolution: Float, saturation: Float, contrast: Float, exposure: Float)
    fun setTorch(on: Boolean)
    /** true : image de caméscope ; false : aperçu normal, qui cache la scène 3D. */
    fun setFootage(on: Boolean)
    fun setClean(on: Boolean)
    fun setGlitch(amount: Float)
    fun close()
}

interface ModelHandle {
    fun setVisible(visible: Boolean)
    fun setPosition(x: Float, y: Float, z: Float)
    fun setRotation(x: Float, y: Float, z: Float)
    fun setScale(x: Float, y: Float, z: Float)
    fun play(animation: String, speed: Float, loop: Boolean)
    fun stop(animation: String)
    fun materials(): List<String>
    /** Couleur linéaire, 0..1. */
    fun setColor(material: String, r: Float, g: Float, b: Float, a: Float)
}

interface MapListener { fun onSelect(id: Int) }

interface MapHost {
    val view: Any
    fun clear()
    fun addPlace(id: Int, lat: Double, lon: Double, selected: Boolean)
    fun setPlayer(lat: Double, lon: Double)
    fun center(lat: Double, lon: Double)
    /** Affiche ce qui a été ajouté depuis [clear]. */
    fun commit()
}
