package com.leo.arperso

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

const val GHOUL_MODEL = "models/ghoul.glb"

/** Hauteur supposée du téléphone au-dessus du sol (tenu à hauteur de poitrine), en mètres. */
const val PHONE_HEIGHT_M = 1.3f

/** Couleurs du carnet : vieux papier sombre (il se lit la nuit, sans éblouir) et encre claire. */
internal object Paper {
    val sheet = Color(0xFF1C160E)
    val raised = Color(0xFF2E2517)
    val line = Color(0xFF5C4B30)
    val ink = Color(0xFFF1E6CF)
    val faded = Color(0xFFB9A684)
    val red = Color(0xFFFF6B57)
    val button = Color(0xFF7A1010)
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 15.sp,
        textAlign = TextAlign.Center,
        modifier = modifier
            .systemBarsPadding()
            .padding(16.dp)
            .background(Color(0xAA000000), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    )
}

/** Page du carnet : papier sombre et moucheté. Arrête les gestes destinés à l'écran du dessous. */
@Composable
internal fun PaperPage(content: @Composable () -> Unit) {
    val specks = remember {
        val r = Random(7)
        List(500) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) }
    }
    Box(Modifier.fillMaxSize().background(Paper.sheet).pointerInput(Unit) {}) {
        Canvas(Modifier.fillMaxSize()) {
            for ((x, y, k) in specks) {
                drawCircle(Paper.faded.copy(alpha = 0.03f + 0.07f * k), 0.6f + 1.8f * k, Offset(x * size.width, y * size.height))
            }
        }
        content()
    }
}

/** Grand bouton à l'encre, 56 dp de haut. */
@Composable
internal fun InkButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, primary: Boolean = true,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier.fillMaxWidth().heightIn(min = 56.dp)
            .background(if (primary && enabled) Paper.button else Paper.raised, shape)
            .border(1.5.dp, if (primary && enabled) Paper.red else Paper.line, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, color = if (enabled) Paper.ink else Paper.faded, fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center
        )
    }
}

/**
 * Demande de confirmation par-dessus l'écran (carnet, bouton QUITTER).
 * Pas une fenêtre Android : la barre système ne réapparaît donc pas.
 */
@Composable
fun ConfirmPanel(
    title: String, body: String, confirm: String, cancel: String, onConfirm: () -> Unit, onCancel: () -> Unit,
    /** false pour QUITTER : c'est alors « continuer » qui ressort. */
    confirmIsMain: Boolean = true,
) {
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000)).pointerInput(Unit) {}.systemBarsPadding().padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).background(Paper.sheet, RoundedCornerShape(16.dp))
                .border(1.5.dp, Paper.line, RoundedCornerShape(16.dp))
                .verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(title, color = Paper.ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text(body, color = Paper.ink, fontSize = 17.sp, lineHeight = 25.sp)
            InkButton(confirm, onConfirm, primary = confirmIsMain)
            InkButton(cancel, onCancel, primary = !confirmIsMain)
        }
    }
}
