package com.fitcounter.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitcounter.logic.ProductRating
import com.fitcounter.ui.theme.Fc

fun scoreColor(score: Int): Color = when {
    score >= 75 -> Fc.Accent
    score >= 55 -> Fc.Fiber
    score >= 35 -> Fc.Fat
    else -> Fc.Danger
}

fun gradeColor(g: Char): Color = when (g) {
    'A' -> Color(0xFF1E8F4E)
    'B' -> Color(0xFF7AC143)
    'C' -> Color(0xFFF5C400)
    'D' -> Color(0xFFEF7D00)
    else -> Color(0xFFE63E11)
}

/** Mała plakietka z literą Nutri-Score. */
@Composable
fun GradeBadge(g: Char, modifier: Modifier = Modifier) {
    Box(
        modifier.size(22.dp).clip(RoundedCornerShape(6.dp)).background(gradeColor(g)),
        contentAlignment = Alignment.Center,
    ) { Text(g.toString(), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium) }
}

/** Karta oceny produktu: wynik 0–100, Nutri-Score, plusy, minusy, dodatki. */
@Composable
fun RatingCard(r: ProductRating, modifier: Modifier = Modifier, compact: Boolean = false) {
    FcCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(if (compact) 48.dp else 60.dp).clip(CircleShape).background(scoreColor(r.score).copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("${r.score}", color = scoreColor(r.score), fontWeight = FontWeight.Bold,
                    style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(r.label, style = MaterialTheme.typography.titleMedium, color = scoreColor(r.score))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                    Text("Nutri-Score ", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
                    GradeBadge(r.nutriGrade)
                    r.ingredientCount?.let { Text("  ·  $it " + plSkladnik(it), color = Fc.TextDim, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        if (r.ingredientCount == null) {
            Text("Bez składu ocena opiera się tylko na wartościach odżywczych.", color = Fc.TextDim,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
        if (!compact || r.pros.size + r.cons.size <= 6) {
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                r.pros.forEach { Text("＋ $it", color = Fc.Fiber, style = MaterialTheme.typography.bodySmall) }
                r.cons.forEach { Text("－ $it", color = Fc.Fat, style = MaterialTheme.typography.bodySmall) }
            }
        }
        if (r.additives.isNotEmpty()) {
            Text("Dodatki do ograniczenia: " + r.additives.joinToString(", "), color = Fc.Danger,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

private fun plSkladnik(n: Int): String = when {
    n == 1 -> "składnik"
    n % 10 in 2..4 && n % 100 !in 12..14 -> "składniki"
    else -> "składników"
}
