@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package com.leo.arperso

import android.content.Context
import android.view.View
import androidx.lifecycle.LifecycleOwner

/** Commandes de la caméra, mêmes noms que la vue Android. L'image « caméscope » est faite par app/Sources/Footage.swift. */
class FootageCameraView(context: Context, lifecycleOwner: LifecycleOwner) : View() {
    private val stage = checkNotNull(Stages.current) { "la scène 3D doit être créée avant la caméra" }

    var torch = false
        set(value) { if (field != value) { field = value; stage.setTorch(value) } }
    var footageMode = false
        set(value) { if (field != value) { field = value; stage.setFootage(value) } }
    var glitch = 0f
        set(value) { if (field != value) { field = value; stage.setGlitch(value) } }
    var clean = false
        set(value) { if (field != value) { field = value; stage.setClean(value) } }

    fun release() { torch = false }
}

/** La scène affichée : la caméra et la créature partagent la même vue. */
object Stages {
    var current: StageHost? = null
        internal set
}
