@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package android.os

import com.leo.arperso.Platform
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object Build { object VERSION { const val SDK_INT = 34 } }

class Looper private constructor() {
    companion object {
        private val main = Looper()
        fun getMainLooper() = main
    }
}

object VibratorManager { val defaultVibrator = Vibrator }

object Vibrator {
    @OptIn(DelicateCoroutinesApi::class)
    fun vibrate(effect: VibrationEffect) {
        GlobalScope.launch(Dispatchers.Main) {
            effect.timings.forEachIndexed { i, ms ->
                if (i % 2 == 1) Platform.current.vibrate(ms.toInt()) // pairs : silences, impairs : vibrations
                delay(ms)
            }
        }
    }
}

class VibrationEffect private constructor(internal val timings: LongArray) {
    companion object { fun createWaveform(timings: LongArray, repeat: Int) = VibrationEffect(timings) }
}
