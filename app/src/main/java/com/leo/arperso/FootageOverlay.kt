package com.leo.arperso

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlin.random.Random

private val hudStyle = TextStyle(
    color = Color(0xFFEFEFEF),
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Bold,
    fontSize = 18.sp,
    shadow = Shadow(Color.Black, Offset(2f, 2f), 2f)
)

/**
 * Grain, lignes, vignettage, texte de caméscope et défauts de bande, par-dessus l'image.
 *
 * [tapeSeconds] vient de la mission : quand il recule, c'est un signe ; il est donc affiché en grand et rien
 * d'autre ne défile à côté. [hold] (0..1) = emprise restante sur la créature, montrée par les barres « SP ».
 * Les défauts changent au plus 2,5 fois par seconde et ne couvrent jamais tout l'écran : aucun flash.
 */
@Composable
fun FootageOverlay(
    glitch: () -> Float, tapeSeconds: Double, hold: Double, jammed: Boolean, modifier: Modifier = Modifier,
) {
    val noise = remember { List(4) { noiseBitmap(96, 170) } }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) withFrameMillis { now = System.currentTimeMillis() }
    }

    Box(modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            val g = glitch().coerceIn(0f, 1f)
            // Grain animé
            drawImage(
                noise[(now / 50 % noise.size).toInt()],
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(96, 170),
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                alpha = 0.16f + g * 0.3f,
                filterQuality = FilterQuality.None
            )
            // Bande claire qui défile lentement (défaut de tracking)
            val bandY = (now / 12 % (size.height + 200).toLong()).toFloat() - 100f
            drawRect(Color.White.copy(alpha = 0.05f), Offset(0f, bandY), Size(size.width, 40f))
            // Défauts de bande : barres fines qui glissent, tirées au sort toutes les 0,4 s.
            val turn = now / 400
            val r = Random(turn)
            val slide = (now % 400) / 400f * 24.dp.toPx()
            val bars = (g * 9).roundToInt() + if (r.nextInt(14) == 0) 1 else 0
            repeat(bars) {
                val y = r.nextFloat() * size.height
                val c = if (r.nextBoolean()) Color.White else Color(0xFF7FFFD4)
                val alpha = 0.10f + r.nextFloat() * 0.18f
                drawRect(c.copy(alpha = alpha), Offset(0f, y + slide), Size(size.width, (1f + r.nextFloat() * 6f).dp.toPx()))
            }
        }
        // Parties fixes, dessinées une seule fois : lignes de balayage et vignettage.
        Spacer(
            Modifier.fillMaxSize().drawWithCache {
                val vignette = Brush.radialGradient(
                    0.55f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.85f),
                    center = Offset(size.width / 2, size.height / 2),
                    radius = size.maxDimension * 0.62f
                )
                onDrawBehind {
                    var y = 0f
                    while (y < size.height) {
                        drawRect(Color.Black.copy(alpha = 0.22f), Offset(0f, y), Size(size.width, 2f))
                        y += 6f
                    }
                    drawRect(vignette)
                }
            }
        )

        // Texte de caméscope, juste au-dessus de la barre d'outils.
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().systemBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = TOOL_BAR_SPACE + 4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            Column(Modifier.weight(1f)) {
                val blink by remember { derivedStateOf { (now / 600) % 2 == 0L } }
                // « REC » reste toujours lisible : seul le point clignote.
                Text(if (blink) "● REC" else "  REC", style = hudStyle.copy(color = Color(0xFFFF5A5A)))
                val t = tapeSeconds.coerceAtLeast(0.0).toInt()
                Text(
                    if (jammed) "--:--:--" else "%02d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60),
                    style = hudStyle.copy(fontSize = 32.sp), maxLines = 1, softWrap = false
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(if (hold <= 0.0) "SP VIDE" else "SP", style = hudStyle)
                Spacer(Modifier.height(4.dp))
                Segments(hold, 6, Color(0xFFEFEFEF))
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

private fun noiseBitmap(w: Int, h: Int): ImageBitmap {
    val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val px = IntArray(w * h) {
        val v = Random.nextInt(256)
        val a = Random.nextInt(60, 200)
        (a shl 24) or (v shl 16) or (v shl 8) or v
    }
    bmp.setPixels(px, 0, w, 0, 0, w, h)
    return bmp.asImageBitmap()
}
