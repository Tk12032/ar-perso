package com.leo.arperso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Fin d'enquête : ce que c'était, ce qu'on peut en retenir, le score, puis le classement. */
@Composable
fun RecapScreen(verdict: Verdict, ranking: List<RankRow>, onExit: () -> Unit) {
    BackHandler(onBack = onExit)
    PaperPage {
        Column(Modifier.fillMaxSize().systemBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.weight(1f).widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Section(Texts.RECAP)
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    // La vraie couleur, cerclée de clair : la noire reste visible sur le papier sombre.
                    Canvas(Modifier.size(52.dp)) {
                        drawCircle(Color(verdict.creature.color), size.width * 0.44f)
                        drawCircle(Paper.ink, size.width * 0.44f, style = Stroke(2.dp.toPx()))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(verdict.creature.label, color = Paper.ink, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 30.sp)
                        Text(Texts.verdict(verdict), color = Paper.ink, fontSize = 17.sp, lineHeight = 22.sp)
                    }
                }
                Text(
                    Texts.advice(verdict), color = Paper.ink, fontSize = 17.sp, lineHeight = 24.sp,
                    modifier = Modifier.fillMaxWidth().background(Paper.raised, RoundedCornerShape(10.dp)).padding(12.dp)
                )
                Spacer(Modifier.height(16.dp))
                RecapTable(verdict)
                Texts.contacts(verdict.contacts)?.let {
                    Text(it, color = Paper.faded, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
                }

                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${verdict.score}", color = Paper.ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 40.sp)
                    Text(" / 180", color = Paper.faded, fontFamily = FontFamily.Monospace, fontSize = 20.sp, modifier = Modifier.padding(bottom = 6.dp))
                }
                ScoreLine("Preuves", verdict.proofPoints, 60)
                ScoreLine("Identification", verdict.identPoints, 100)
                ScoreLine("Film", verdict.filmPoints, 20)
                if (!verdict.ranked) {
                    Text(
                        listOfNotNull(Texts.NOT_RANKED, verdict.note?.takeIf { it.isNotBlank() }).joinToString(" : "),
                        color = Paper.faded, fontSize = 15.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 8.dp)
                    )
                }

                Spacer(Modifier.height(24.dp))
                Section(Texts.RANKING)
                Spacer(Modifier.height(6.dp))
                if (ranking.isEmpty()) {
                    Text(Texts.RANKING_OFFLINE, color = Paper.faded, fontSize = 15.sp, lineHeight = 20.sp)
                } else {
                    RankHeader()
                    ranking.take(10).forEachIndexed { i, r -> RankLine(i + 1, r) }
                    // Au-delà des dix premiers, le joueur voit quand même sa place.
                    val mine = ranking.indexOfFirst { it.me }
                    if (mine >= 10) RankLine(mine + 1, ranking[mine])
                }
            }
            Box(Modifier.widthIn(max = 560.dp).padding(horizontal = 16.dp, vertical = 10.dp)) {
                InkButton(Texts.BACK_TO_MAP, onExit)
            }
        }
    }
}

@Composable
private fun Section(text: String) =
    Text(text, color = Paper.faded, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 14.sp)

@Composable
private fun ScoreLine(label: String, points: Int, max: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween) {
        Text(label, color = Paper.ink, fontSize = 16.sp)
        Text("$points / $max", color = Paper.ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}
