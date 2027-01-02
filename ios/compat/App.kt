package com.leo.arperso

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Même enchaînement d'écrans que MainActivity. */
@Composable
internal fun App() {
    val context = LocalContext.current
    var player by remember { mutableStateOf(Player.load(context)) }
    var hunt by remember { mutableStateOf<Hunt?>(null) }
    val p = player
    val h = hunt
    when {
        p == null -> PseudoScreen(onDone = { player = it })
        h != null -> MissionScreen(hunt = h, player = p, onExit = { hunt = null })
        else -> HuntScreen(p, onEncounter = { hunt = it })
    }
}
