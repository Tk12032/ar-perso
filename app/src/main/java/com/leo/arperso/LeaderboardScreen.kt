package com.leo.arperso

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Classement général. [rows] = null : chargement en cours, ou [error]. */
@Composable
fun LeaderboardScreen(rows: List<RankRow>?, error: String?, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    PaperPage {
        Column(Modifier.fillMaxSize().systemBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 560.dp).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        Texts.RANKING, color = Paper.ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
                        fontSize = 22.sp, modifier = Modifier.weight(1f)
                    )
                    TopChip("✕ FERMER", onClose)
                }
                Text(Texts.RANKING_RULE, color = Paper.faded, fontSize = 15.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(12.dp))
                val message = error ?: if (rows == null) Texts.RANKING_LOADING else if (rows.isEmpty()) Texts.RANKING_EMPTY else null
                if (message != null) {
                    Text(message, color = Paper.ink, fontSize = 17.sp, lineHeight = 24.sp, modifier = Modifier.padding(top = 12.dp))
                } else if (rows != null) {
                    RankHeader()
                    LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
                        itemsIndexed(rows) { i, r -> RankLine(i + 1, r) }
                    }
                }
            }
        }
    }
}

private val RankWidth = 38.dp
private val TotalWidth = 76.dp

@Composable
internal fun RankHeader() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Spacer(Modifier.width(RankWidth))
        Text("Joueur", color = Paper.faded, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text("Points", color = Paper.faded, fontSize = 14.sp, textAlign = TextAlign.End, modifier = Modifier.width(TotalWidth))
    }
}

/** Une ligne du classement. Celle du joueur est encadrée et porte « toi ». */
@Composable
internal fun RankLine(rank: Int, r: RankRow) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .background(if (r.me) Paper.raised else Color.Transparent, shape)
            .border(1.5.dp, if (r.me) Paper.ink else Color.Transparent, shape)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "$rank", color = Paper.ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
            fontSize = 18.sp, maxLines = 1, softWrap = false, modifier = Modifier.width(RankWidth)
        )
        Column(Modifier.weight(1f).padding(end = 6.dp)) {
            Row {
                Text(
                    r.pseudo, color = Paper.ink, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (r.me) Text(" (toi)", color = Paper.ink, fontSize = 17.sp, maxLines = 1)
            }
            Text(
                "${r.hunts} enquête${if (r.hunts > 1) "s" else ""} · ${r.identified} juste${if (r.identified > 1) "s" else ""}",
                color = Paper.faded, fontSize = 14.sp, lineHeight = 18.sp
            )
        }
        Text(
            "${r.total}", color = Paper.ink, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold,
            fontSize = 19.sp, textAlign = TextAlign.End, maxLines = 1, softWrap = false, modifier = Modifier.width(TotalWidth)
        )
    }
}
