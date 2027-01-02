package com.leo.arperso

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Carte des lieux, version iPhone : mêmes fonds et mêmes signes à l'encre, dessinés par app/Sources/ZoneMap.swift. */
@Composable
internal fun ZoneMap(fix: Fix?, zones: List<Zone>, selected: Zone?, onSelect: (Zone) -> Unit, modifier: Modifier) {
    // Seul un point est montré : le contour de la zone reste un secret de l'admin.
    val all = if (selected != null && selected.id == 0) zones + selected else zones
    val places by rememberUpdatedState(all)
    val select by rememberUpdatedState(onSelect)
    var centered by remember { mutableStateOf(false) }
    val map = remember {
        Platform.current.createMap(object : MapListener {
            override fun onSelect(id: Int) { places.firstOrNull { it.id == id }?.let { select(it) } }
        })
    }
    LaunchedEffect(all, selected?.id, fix) {
        map.clear()
        for (z in all) map.addPlace(z.id, z.lat, z.lon, selected = z.id == selected?.id)
        fix?.let {
            map.setPlayer(it.lat, it.lon)
            if (!centered) { map.center(it.lat, it.lon); centered = true }
        }
        map.commit()
    }
    Box(modifier) {
        NativeView(map.view, Modifier.fillMaxSize())
        PaperGrain(Modifier.fillMaxSize())
        Text(
            "© OpenStreetMap", color = Color(0xFF3B2A14), fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomEnd).background(Color(0x99D9C9A3)).padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}
