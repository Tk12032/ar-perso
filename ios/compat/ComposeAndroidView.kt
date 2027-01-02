@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package androidx.compose.ui.viewinterop

import android.content.Context
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

/** Les seules vues posées ainsi par le jeu pilotent [com.leo.arperso.StageHost], déjà affiché par la scène 3D. */
@Composable
fun <T : View> AndroidView(
    factory: (Context) -> T, modifier: Modifier = Modifier, onRelease: (T) -> Unit = {}, update: (T) -> Unit = {},
) {
    val context = LocalContext.current
    val view = remember { factory(context) }
    update(view)
    DisposableEffect(Unit) { onDispose { onRelease(view) } }
}
