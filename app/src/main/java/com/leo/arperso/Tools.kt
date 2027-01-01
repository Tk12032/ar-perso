package com.leo.arperso

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Les outils du chasseur. Un seul en main à la fois ; NONE = mains vides, téléphone sans outil. */
enum class Tool(val label: String) {
    NONE(""),
    CAMCORDER("CAMÉSCOPE"),
    EMF("EMF"),
    LAMP("LAMPE"),
    RADIO("RADIO"),
    THERMO("THERMO"),
}

private val Mono = FontFamily.Monospace
private val Dim = Color(0xFFB5B5B5)
private val Case = Color(0xFF1B1B1B)
private val CaseEdge = Color(0xFF3A3A3A)

/*
 * Découpage de l'écran de mission, du haut vers le bas :
 *   0 – 88 dp     boutons du haut (CARNET, QUITTER), posés par l'écran de mission ;
 *   92 – 190 dp   indications (HintBanner) ;
 *   ensuite       l'appareil en main ;
 *   en bas        la barre d'outils, TOOL_BAR_SPACE avec ses marges.
 * Rien ne se pose sur la zone d'un autre.
 */
private val HINT_TOP = 92.dp
private val DEVICE_TOP = 192.dp
val TOOL_BAR_SPACE = 92.dp

private fun accent(t: Tool) = when (t) {
    Tool.CAMCORDER -> Color(0xFFFF6B6B)
    Tool.EMF -> Color(0xFF7CFF8A)
    Tool.LAMP -> Color(0xFFFFD166)
    Tool.RADIO -> Color(0xFFC9A6FF)
    Tool.THERMO -> Color(0xFF7FD8FF)
    Tool.NONE -> Color.White
}

/** Largeur donnée à chaque outil, selon la longueur de son nom : aucun nom ne se coupe à 360 dp. */
private fun share(t: Tool) = when (t) {
    Tool.CAMCORDER -> 88f
    Tool.EMF -> 50f
    Tool.THERMO -> 64f
    else -> 56f
}

/**
 * Barre d'outils en bas de l'écran. Toucher l'outil en main le range (à gérer dans [onSelect]).
 * L'outil en main est plein, avec « ranger » dessous. [battery] (0..1) s'affiche sous la lampe.
 */
@Composable
fun ToolBar(current: Tool, battery: Double, onSelect: (Tool) -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    // Au-delà de 120 %, le texte ne grossit plus ici : cinq noms doivent tenir côte à côte.
    CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, 1.2f))) {
        Row(
            modifier.fillMaxWidth().systemBarsPadding().padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (t in Tool.entries) if (t != Tool.NONE) {
                val active = t == current
                val color = accent(t)
                val shape = RoundedCornerShape(12.dp)
                Column(
                    Modifier
                        .weight(share(t))
                        .height(68.dp)
                        .background(if (active) color else Color(0xD9000000), shape)
                        .border(1.5.dp, if (active) color else Color(0x66FFFFFF), shape)
                        .selectable(selected = active, role = Role.Tab) { onSelect(t) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    val ink = if (active) Color.Black else Color.White
                    Canvas(Modifier.size(24.dp)) { toolIcon(t, if (active) Color.Black else color) }
                    Text(
                        t.label, color = ink, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        maxLines = 1, softWrap = false
                    )
                    val under = when {
                        active -> "ranger"
                        t == Tool.LAMP -> if (battery <= 0) "vide" else percent(battery)
                        else -> null
                    }
                    if (under != null) Text(under, color = ink, fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Arrondi vers le haut : 0 % veut vraiment dire vide. */
private fun percent(x: Double) = "${ceil(x.coerceIn(0.0, 1.0) * 100).toInt()} %"

/** Pictogrammes dessinés : les symboles de la police varient trop d'un téléphone à l'autre. */
private fun DrawScope.toolIcon(t: Tool, c: Color) {
    val u = size.minDimension / 24f
    val line = Stroke(2.2f * u, cap = StrokeCap.Round)
    fun at(x: Float, y: Float) = Offset(x * u, y * u)
    when (t) {
        Tool.CAMCORDER -> {
            drawRoundRect(c, at(2f, 7f), Size(13f * u, 11f * u), CornerRadius(2f * u))
            drawPath(Path().apply {
                moveTo(16.5f * u, 12f * u); lineTo(22f * u, 7.5f * u); lineTo(22f * u, 17.5f * u); lineTo(16.5f * u, 13.5f * u); close()
            }, c)
        }
        Tool.EMF -> for (k in 0..4) {
            val h = 5f + 3.4f * k
            drawRoundRect(c, at(2f + 4.2f * k, 21f - h), Size(3f * u, h * u), CornerRadius(u))
        }
        Tool.LAMP -> {
            drawPath(Path().apply {
                moveTo(2f * u, 10f * u); lineTo(9f * u, 10f * u); lineTo(13f * u, 7f * u); lineTo(13f * u, 17f * u)
                lineTo(9f * u, 14f * u); lineTo(2f * u, 14f * u); close()
            }, c)
            drawLine(c, at(16f, 12f), at(22f, 12f), line.width, StrokeCap.Round)
            drawLine(c, at(16f, 8f), at(21f, 5f), line.width, StrokeCap.Round)
            drawLine(c, at(16f, 16f), at(21f, 19f), line.width, StrokeCap.Round)
        }
        Tool.RADIO -> {
            drawLine(c, at(6f, 9f), at(17f, 2.5f), line.width, StrokeCap.Round)
            drawRoundRect(c, at(2f, 9f), Size(20f * u, 12f * u), CornerRadius(2f * u), style = line)
            drawCircle(c, 3f * u, at(8f, 15f))
            drawLine(c, at(14f, 13.5f), at(18.5f, 13.5f), line.width, StrokeCap.Round)
            drawLine(c, at(14f, 17f), at(18.5f, 17f), line.width, StrokeCap.Round)
        }
        Tool.THERMO -> {
            drawRoundRect(c, at(9f, 2f), Size(6f * u, 15f * u), CornerRadius(3f * u), style = line)
            drawCircle(c, 4.5f * u, at(12f, 18f))
            drawLine(c, at(12f, 8f), at(12f, 17f), line.width, StrokeCap.Round)
        }
        Tool.NONE -> Unit
    }
}

/** Fond noir et boîtier d'un appareil, entre les indications et la barre d'outils. */
@Composable
private fun Device(name: String, help: String, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xFF0B0B0B)).systemBarsPadding()
            .padding(top = DEVICE_TOP, bottom = TOOL_BAR_SPACE),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                Modifier.widthIn(max = 360.dp).fillMaxWidth()
                    .background(Case, RoundedCornerShape(24.dp))
                    .border(3.dp, CaseEdge, RoundedCornerShape(24.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(name, color = Dim, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                content()
            }
            Spacer(Modifier.height(12.dp))
            Text(help, color = Dim, fontSize = 15.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Reading(text: String, color: Color, size: Int) =
    Text(text, color = color, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = size.sp, maxLines = 1, softWrap = false)

/** Détecteur EMF en plein écran : on ne voit plus la caméra, seulement l'appareil. [level] de 0 à 5. */
@Composable
fun EmfScreen(level: Int, jammed: Boolean) {
    val colors = listOf(0xFF3DDC57, 0xFF9BE22D, 0xFFF5D31B, 0xFFFF8A1F, 0xFFFF5A4D)
    val shown = if (jammed) 0 else level.coerceIn(0, 5)
    Device("EMF-5", Texts.EMF_HELP) {
        Row(Modifier.height(112.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
            colors.forEachIndexed { i, c ->
                val lit = shown > i
                // Barres de plus en plus hautes : le niveau se lit à la forme, pas seulement à la couleur.
                Box(
                    Modifier.weight(1f).fillMaxHeight(0.44f + 0.14f * i)
                        .background(if (lit) Color(c) else Color(0xFF101010), RoundedCornerShape(8.dp))
                        .border(2.dp, if (lit) Color(c) else Color(0xFF4A4A4A), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${i + 1}", color = if (lit) Color.Black else Dim, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (jammed) Reading(Texts.NO_READING, Color.White, 22)
        else Reading("NIVEAU $shown", if (shown == 0) Dim else Color(colors[shown - 1]), 30)
    }
}

/** Thermomètre : grand afficheur et échelle avec le zéro marqué. */
@Composable
fun ThermoScreen(temperature: Double, jammed: Boolean) {
    // Arrondi avant de comparer : « −0,0 » n'existe pas à l'écran.
    val tenths = (temperature * 10).roundToInt()
    val below = tenths < 0
    val color = if (below) Color(0xFF7FD8FF) else Color(0xFFFFD9A0)
    Device("THERMOMÈTRE", Texts.THERMO_HELP) {
        if (jammed) {
            Box(Modifier.height(96.dp), Alignment.Center) { Reading(Texts.NO_READING, Color.White, 22) }
        } else {
            val number = String.format(Locale.FRANCE, "%d,%d", kotlin.math.abs(tenths) / 10, kotlin.math.abs(tenths) % 10)
            Reading((if (below) "−" else "") + number + "°", color, 54)
            Reading(if (below) Texts.THERMO_BELOW else Texts.THERMO_ABOVE, color, 16)
        }
        Spacer(Modifier.height(14.dp))
        Canvas(Modifier.fillMaxWidth().height(28.dp)) {
            val from = -8f
            val to = 16f
            fun x(t: Float) = (t - from) / (to - from) * size.width
            val mid = 14.dp.toPx()
            val thick = 10.dp.toPx()
            drawRoundRect(Color(0xFF101010), Offset(0f, mid - thick / 2), Size(size.width, thick), CornerRadius(thick / 2))
            if (!jammed) {
                val v = x(temperature.toFloat().coerceIn(from, to))
                drawRect(color, Offset(minOf(x(0f), v), mid - thick / 2), Size(kotlin.math.abs(v - x(0f)), thick))
                drawCircle(color, 9.dp.toPx(), Offset(v.coerceIn(9.dp.toPx(), size.width - 9.dp.toPx()), mid))
            }
            drawLine(Color.White, Offset(x(0f), 0f), Offset(x(0f), size.height), 3.dp.toPx())
        }
        Box(Modifier.fillMaxWidth()) {
            Text("−8", color = Dim, fontFamily = Mono, fontSize = 14.sp)
            // Zéro au tiers de l'échelle (−8 à +16).
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.weight(2f), Alignment.Center) {
                    Text("0", color = Color.White, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                Spacer(Modifier.weight(1f))
            }
            Text("+16", color = Dim, fontFamily = Mono, fontSize = 14.sp, modifier = Modifier.align(Alignment.TopEnd))
        }
    }
}

/** Radio : un haut-parleur et un grand bouton. [ready] = recharge de la question, 0..1 (1 = prête). */
@Composable
fun RadioScreen(ready: Double, jammed: Boolean, onAsk: () -> Unit) {
    val color = accent(Tool.RADIO)
    val can = ready >= 1.0 && !jammed
    Device("RADIO", Texts.RADIO_HELP) {
        Canvas(Modifier.fillMaxWidth().height(84.dp)) {
            val step = 12.dp.toPx()
            val cols = (size.width / step).toInt()
            val rows = (size.height / step).toInt()
            val ox = (size.width - (cols - 1) * step) / 2
            val oy = (size.height - (rows - 1) * step) / 2
            for (i in 0 until cols) for (j in 0 until rows) {
                drawCircle(Color(0xFF050505), 4.dp.toPx(), Offset(ox + i * step, oy + j * step))
            }
        }
        Spacer(Modifier.height(14.dp))
        val shape = RoundedCornerShape(14.dp)
        Box(
            Modifier.fillMaxWidth().height(72.dp)
                .background(if (can) color else Color(0xFF101010), shape)
                .border(2.dp, if (can) color else Color(0xFF5A5A5A), shape)
                .clickable(enabled = can, role = Role.Button, onClick = onAsk),
            contentAlignment = Alignment.Center
        ) {
            Reading(
                when { jammed -> Texts.NO_READING; can -> Texts.RADIO_ASK; else -> Texts.RADIO_LISTEN },
                if (can) Color.Black else Color.White, if (LocalDensity.current.fontScale > 1.15f) 16 else 19
            )
            if (!can && !jammed) {
                // Recharge : une barre qui se remplit au bas du bouton.
                Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 14.dp, vertical = 8.dp).fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth(ready.coerceIn(0.0, 1.0).toFloat()).height(5.dp).background(color, RoundedCornerShape(3.dp)))
                }
            }
        }
    }
}

/** Lampe : la caméra reste visible. Les bords assombris indiquent où porte le faisceau. */
@Composable
fun LampOverlay(battery: Double, jammed: Boolean) {
    val empty = battery <= 0
    val color = accent(Tool.LAMP)
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.radialGradient(
                    0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f),
                    center = center, radius = size.maxDimension * 0.55f
                )
            )
        }
        Column(
            Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(bottom = TOOL_BAR_SPACE + 4.dp)
                .background(Color(0xCC000000), RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Reading(
                when {
                    empty -> Texts.LAMP_EMPTY
                    jammed -> Texts.NO_READING
                    else -> "${Texts.LAMP_BATTERY} ${percent(battery)}"
                },
                Color.White, 18
            )
            Spacer(Modifier.height(6.dp))
            Segments(battery, 10, color)
        }
    }
}

/** Jauge en segments : pleins ou vides, lisible sans la couleur. */
@Composable
internal fun Segments(value: Double, count: Int, color: Color) {
    val on = ceil(value.coerceIn(0.0, 1.0) * count - 1e-6).toInt()
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(count) { i ->
            Box(
                Modifier.size(width = 14.dp, height = 18.dp)
                    .background(if (i < on) color else Color.Transparent, RoundedCornerShape(2.dp))
                    .border(1.5.dp, if (i < on) color else Color(0xAAFFFFFF), RoundedCornerShape(2.dp))
            )
        }
    }
}

/**
 * Écran assombri en marche (il reste un quart de la lumière). À poser sous la barre d'outils, les boutons
 * du haut et [HintBanner]. Apparaît en fondu : un arrêt bref ne fait pas clignoter l'écran.
 */
@Composable
fun WalkingVeil(tooFast: Boolean) {
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) { fade.animateTo(1f, tween(500)) }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(Color(0xBF000000)).systemBarsPadding()
            .padding(top = DEVICE_TOP, bottom = TOOL_BAR_SPACE, start = 20.dp, end = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.background(Color.Black, RoundedCornerShape(16.dp))
                .border(2.dp, if (tooFast) Color(0xFFFFD166) else Color(0x66FFFFFF), RoundedCornerShape(16.dp))
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                if (tooFast) Texts.TOO_FAST else Texts.WALKING, color = Color(0xFFE6E6E6), fontWeight = FontWeight.Bold,
                fontSize = if (tooFast) 32.sp else 24.sp, textAlign = TextAlign.Center, lineHeight = 34.sp
            )
            if (tooFast) Text(Texts.TOO_FAST_WHY, color = Color(0xFFE6E6E6), fontSize = 17.sp, textAlign = TextAlign.Center)
        }
    }
}

/** Indication au joueur, sous les boutons du haut, loin de la barre d'outils. null = rien. */
@Composable
fun HintBanner(text: String?) {
    // Garde la dernière phrase le temps du fondu de sortie.
    var last by remember { mutableStateOf("") }
    if (text != null && text != last) last = text
    Box(Modifier.fillMaxSize().systemBarsPadding().padding(top = HINT_TOP, start = 12.dp, end = 12.dp)) {
        AnimatedVisibility(text != null, Modifier.align(Alignment.TopCenter), fadeIn(tween(300)), fadeOut(tween(500))) {
            Text(
                last, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 18.sp, lineHeight = 24.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 480.dp)
                    .background(Color(0xE6000000), RoundedCornerShape(12.dp))
                    .border(1.5.dp, Color(0x80FFFFFF), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

/** Bouton du coin haut droit, 48 dp de haut. */
@Composable
fun TopChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier.background(Color(0xB3000000), RoundedCornerShape(10.dp))
            .border(1.dp, Color(0x4DFFFFFF), RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).widthIn(min = 48.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
    }
}
