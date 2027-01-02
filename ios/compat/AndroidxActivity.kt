@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package androidx.activity.compose

import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/** Pas de bouton « retour » sur iPhone : chaque écran du jeu a déjà le sien. */
@Composable
fun BackHandler(enabled: Boolean = true, onBack: () -> Unit) = Unit

class Launcher<I, O>(private val contract: ActivityResultContract<I, O>, private val onResult: (O) -> Unit) {
    fun launch(input: I) = contract.run(input, onResult)
}

@Composable
fun <I, O> rememberLauncherForActivityResult(contract: ActivityResultContract<I, O>, onResult: (O) -> Unit): Launcher<I, O> {
    val current by rememberUpdatedState(onResult)
    return remember { Launcher(contract) { current(it) } }
}
