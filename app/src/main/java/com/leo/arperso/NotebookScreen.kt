package com.leo.arperso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Nom court d'une créature, pour les colonnes et les boutons. */
private val Creature.short get() = label.substringAfterLast(' ').replaceFirstChar { it.uppercase() }

/**
 * Le carnet. Les cases à cocher et la table des créatures sont sur les mêmes lignes : on lit ce que dit un
 * signe à l'endroit où on le coche. L'appli n'écarte aucune créature elle-même, c'est au joueur de raisonner.
 */
@Composable
fun NotebookScreen(
    checked: Set<Ev>,
    guess: Creature?,
    undecided: Boolean,
    forced: String?,
    sending: Boolean,
    onToggle: (Ev) -> Unit,
    onGuess: (Creature?) -> Unit,
    onConclude: () -> Unit,
    onClose: () -> Unit,
) {
    var confirming by remember { mutableStateOf(false) }
    // Carnet ouvert de force : le bouton retour ne fait rien, pour ne pas effacer l'enquête par erreur.
    BackHandler {
        if (confirming) confirming = false else if (forced == null && !sending) onClose()
    }
    PaperPage {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.widthIn(max = 560.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        Texts.NOTEBOOK, color = Paper.ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                        fontSize = 22.sp, modifier = Modifier.weight(1f)
                    )
                    if (forced == null) TopChip("✕ FERMER") { if (!sending) onClose() }
                }
                if (forced != null) {
                    Text(forced, color = Paper.ink, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp)
                    Spacer(Modifier.height(8.dp))
                }
                SignTable(checked, enabled = !sending, onToggle)
                Text(
                    Texts.NOTEBOOK_RULE, color = Paper.faded, fontSize = 13.sp, lineHeight = 17.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(Modifier.height(10.dp))
                Title(Texts.NOTEBOOK_GUESS)
                Spacer(Modifier.height(6.dp))
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                    Choice(Creature.PALE.label, guess == Creature.PALE, !sending) { onGuess(Creature.PALE) }
                    Choice(Creature.RED.label, guess == Creature.RED, !sending) { onGuess(Creature.RED) }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) {
                    Choice(Creature.BLACK.label, guess == Creature.BLACK, !sending) { onGuess(Creature.BLACK) }
                    Choice(Texts.UNDECIDED, guess == null && undecided, !sending) { onGuess(null) }
                }
                Spacer(Modifier.height(12.dp))
                val answered = guess != null || undecided
                InkButton(
                    when { sending -> Texts.SENDING; answered -> Texts.CONCLUDE; else -> Texts.CONCLUDE_FIRST },
                    onClick = { confirming = true }, enabled = answered && !sending
                )
            }
        }
        if (confirming) {
            ConfirmPanel(
                Texts.CONFIRM_TITLE, Texts.confirmBody(checked.size, guess), Texts.CONFIRM_YES, Texts.CONFIRM_NO,
                onConfirm = { confirming = false; onConclude() }, onCancel = { confirming = false }
            )
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, color = Paper.ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)

private val MarkColumn = 46.dp

/** Six lignes : case à cocher, signe, et quelles créatures le font. */
@Composable
private fun SignTable(checked: Set<Ev>, enabled: Boolean, onToggle: (Ev) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f).padding(end = 8.dp)) { Title(Texts.NOTEBOOK_SIGNS) }
        for (c in Creature.entries) Head(c.short, MarkColumn)
    }
    for (ev in Ev.entries) {
        val on = ev in checked
        Line()
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 48.dp)
                .toggleable(on, enabled = enabled, role = Role.Checkbox) { onToggle(ev) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            CheckBox(on)
            Spacer(Modifier.width(8.dp))
            SignLabel(ev, bold = on)
            for (c in Creature.entries) {
                Mark(ev in c.evidences, MarkColumn, "${c.short} : ${if (ev in c.evidences) "oui" else "non"}")
            }
        }
    }
    Line()
}

@Composable
private fun Line() = Box(Modifier.fillMaxWidth().height(1.dp).background(Paper.line))

@Composable
private fun Head(text: String, width: androidx.compose.ui.unit.Dp) {
    // Taille fixe en dp : ces en-têtes doivent tenir dans leur colonne à toutes les tailles de texte.
    val size = with(androidx.compose.ui.platform.LocalDensity.current) { 13.dp.toSp() }
    Text(
        text, color = Paper.ink, fontWeight = FontWeight.Bold, fontSize = size, maxLines = 1, softWrap = false,
        textAlign = TextAlign.Center, modifier = Modifier.width(width)
    )
}

@Composable
private fun RowScope.SignLabel(ev: Ev, bold: Boolean) = Text(
    ev.label, color = Paper.ink, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    fontSize = 16.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f).padding(vertical = 4.dp)
)

/** Case cochée d'une croix à l'encre, un peu de travers. */
@Composable
private fun CheckBox(on: Boolean) {
    Canvas(Modifier.size(28.dp)) {
        val s = size.width
        drawRoundRect(
            Paper.faded, Offset(s * 0.12f, s * 0.12f), androidx.compose.ui.geometry.Size(s * 0.76f, s * 0.76f),
            androidx.compose.ui.geometry.CornerRadius(s * 0.1f), style = Stroke(2.dp.toPx())
        )
        if (on) {
            val w = 3.5.dp.toPx()
            drawLine(Paper.red, Offset(s * 0.14f, s * 0.2f), Offset(s * 0.9f, s * 0.84f), w, StrokeCap.Round)
            drawLine(Paper.red, Offset(s * 0.86f, s * 0.08f), Offset(s * 0.16f, s * 0.9f), w, StrokeCap.Round)
        }
    }
}

/** Oui = rond plein ; non = petit tiret. Deux formes, pas deux couleurs. */
@Composable
private fun Mark(yes: Boolean, width: androidx.compose.ui.unit.Dp, description: String) {
    Canvas(Modifier.width(width).height(20.dp).semantics { contentDescription = description }) {
        if (yes) drawCircle(Paper.ink, 7.dp.toPx())
        else drawLine(
            Paper.faded, Offset(center.x - 5.dp.toPx(), center.y), Offset(center.x + 5.dp.toPx(), center.y),
            2.dp.toPx(), StrokeCap.Round
        )
    }
}

@Composable
private fun RowScope.Choice(text: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.weight(1f).fillMaxHeight().heightIn(min = 52.dp)
            .background(if (selected) Color(0xFF4A3A20) else Color.Transparent, shape)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) Paper.ink else Paper.line, shape)
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(20.dp)) {
            drawCircle(Paper.faded, size.width * 0.42f, style = Stroke(2.dp.toPx()))
            if (selected) drawCircle(Paper.red, size.width * 0.26f)
        }
        Spacer(Modifier.width(8.dp))
        Text(text, color = Paper.ink, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, fontSize = 15.sp, lineHeight = 19.sp)
    }
}

/** Table du récapitulatif : ce qui a été coché, ce qui s'est produit, ce que la créature possède. */
@Composable
internal fun RecapTable(v: Verdict) {
    val width = 58.dp
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.Bottom) {
        Spacer(Modifier.weight(1f))
        Head("Coché", width); Head("Produit", width); Head("À elle", width)
    }
    for (ev in Ev.entries) {
        Line()
        Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
            SignLabel(ev, bold = ev in v.creature.evidences)
            Mark(ev in v.checked, width, if (ev in v.checked) "coché" else "pas coché")
            Mark(ev in v.shown, width, if (ev in v.shown) "s'est produit" else "ne s'est pas produit")
            Mark(ev in v.creature.evidences, width, if (ev in v.creature.evidences) "elle le fait" else "elle ne le fait pas")
        }
    }
    Line()
}
