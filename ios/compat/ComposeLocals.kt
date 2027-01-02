@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package androidx.compose.ui.platform

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

val LocalContext = staticCompositionLocalOf { Context() }

/** Déplacé dans lifecycle-runtime-compose ; l'appli Android utilise encore l'ancien nom. */
val LocalLifecycleOwner get() = androidx.lifecycle.compose.LocalLifecycleOwner
