package com.leo.arperso

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

/** Carte des lieux. Seul écran qui a une version Android (ici) et une version iPhone (dans ios/). */
@Composable
internal fun ZoneMap(fix: Fix?, zones: List<Zone>, selected: Zone?, onSelect: (Zone) -> Unit, modifier: Modifier) {
    var centered by remember { mutableStateOf(false) }
    val icons = remember { InkIcons() }
    Box(modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                Configuration.getInstance().userAgentValue = ctx.packageName
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                    controller.setZoom(15.0)
                    controller.setCenter(GeoPoint(50.64, 4.67))
                    // Teinte « vieux papier » : la carte ressemble à un relevé à l'encre plutôt qu'à un plan routier.
                    overlayManager.tilesOverlay.setColorFilter(parchmentFilter())
                    overlayManager.tilesOverlay.loadingBackgroundColor = 0xFFD9C9A3.toInt()
                    overlayManager.tilesOverlay.loadingLineColor = 0xFFC9B68C.toInt()
                }
            },
            update = { map ->
                map.overlays.clear()
                val all = if (selected != null && selected.id == 0) zones + selected else zones
                // Seul un point est montré : le contour de la zone reste un secret de l'admin.
                for (z in all) {
                    map.overlays.add(Marker(map).apply {
                        position = GeoPoint(z.lat, z.lon)
                        icon = android.graphics.drawable.BitmapDrawable(
                            map.resources, if (selected?.id == z.id) icons.selected else icons.point
                        )
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        setInfoWindow(null)
                        setOnMarkerClickListener { _, _ -> onSelect(z); true }
                    })
                }
                fix?.let { f ->
                    map.overlays.add(Marker(map).apply {
                        position = GeoPoint(f.lat, f.lon)
                        icon = android.graphics.drawable.BitmapDrawable(map.resources, icons.player)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        setInfoWindow(null)
                    })
                    if (!centered) {
                        map.controller.setCenter(GeoPoint(f.lat, f.lon))
                        centered = true
                    }
                }
                map.invalidate()
            },
            onRelease = { it.onDetach() }
        )
        PaperGrain(Modifier.fillMaxSize())
    }
}

/** Matrice de couleur « parchemin » : niveaux de gris réchauffés, contraste adouci. */
private fun parchmentFilter(): android.graphics.ColorMatrixColorFilter {
    val m = android.graphics.ColorMatrix(
        floatArrayOf(
            0.36f, 0.62f, 0.12f, 0f, 22f,
            0.31f, 0.55f, 0.10f, 0f, 14f,
            0.22f, 0.40f, 0.08f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
    )
    return android.graphics.ColorMatrixColorFilter(m)
}

/** Icônes « dessinées à l'encre » : croix rouge pour un lieu, rond griffonné pour le joueur. */
private class InkIcons {
    val point = cross(0xFF7A1010.toInt(), 54)
    val selected = cross(0xFFD01818.toInt(), 76, circled = true)
    val player = player()

    private fun ink(color: Int, width: Float) = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        strokeWidth = width
        style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND
    }

    private fun cross(color: Int, size: Int, circled: Boolean = false): android.graphics.Bitmap {
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = ink(color, size * 0.09f)
        val m = size * 0.28f
        // Traits légèrement de travers, comme tracés à la main.
        c.drawLine(m, m * 1.05f, size - m * 0.95f, size - m, p)
        c.drawLine(size - m, m * 0.9f, m * 1.1f, size - m * 1.05f, p)
        if (circled) {
            val q = ink(color, size * 0.05f)
            c.drawOval(size * 0.08f, size * 0.12f, size * 0.93f, size * 0.9f, q)
        }
        return bmp
    }

    private fun player(): android.graphics.Bitmap {
        val size = 56
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1B2A44.toInt() }
        c.drawCircle(size / 2f, size / 2f, size * 0.16f, fill)
        val p = ink(0xFF1B2A44.toInt(), 3f)
        c.drawArc(size * 0.12f, size * 0.1f, size * 0.9f, size * 0.88f, 20f, 320f, false, p)
        return bmp
    }
}
