package com.fitcounter.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitcounter.logic.Stats
import com.fitcounter.logic.fmt
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.Routes
import com.fitcounter.ui.components.BarChart
import com.fitcounter.ui.components.Dot
import com.fitcounter.ui.components.FcCard
import com.fitcounter.ui.components.LineChart
import com.fitcounter.ui.components.ProductThumb
import com.fitcounter.ui.components.SectionTitle
import com.fitcounter.ui.components.StatTile
import com.fitcounter.ui.theme.Fc
import java.time.format.TextStyle

@Composable
fun StatsScreen(vm: AppViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    val g = data.goals
    val s = remember(data.entries, data.products, g.kcal) { Stats.summary(data.entries, data.productsById, g.kcal) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Statystyki", style = MaterialTheme.typography.headlineLarge)

        SectionTitle("Kalorie – 7 dni")
        FcCard(Modifier.fillMaxWidth()) {
            BarChart(s.week.map { it.n.kcal }, s.week.map { it.date.dayOfWeek.getDisplayName(TextStyle.SHORT, PL) }, g.kcal)
            Text("Linia przerywana = cel ${g.kcal.fmt()} kcal. Czerwony słupek = ponad 110% celu.", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
        }
        SectionTitle("Białko – 7 dni")
        FcCard(Modifier.fillMaxWidth()) {
            BarChart(s.week.map { it.n.protein }, s.week.map { it.date.dayOfWeek.getDisplayName(TextStyle.SHORT, PL) }, g.protein, color = Fc.Protein)
        }

        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Śr. 7 dni", s.avg7.kcal.fmt(), Modifier.weight(1f), "kcal / dzień")
            StatTile("Śr. 30 dni", s.avg30.kcal.fmt(), Modifier.weight(1f), "kcal / dzień")
            StatTile("Od początku", s.avgAll.kcal.fmt(), Modifier.weight(1f), "kcal / dzień")
        }
        Spacer(Modifier.height(10.dp))
        val bal = s.weekBalanceKcal
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(
                "Bilans 7 dni", (if (bal > 0) "+" else "") + bal.fmt(), Modifier.weight(1f),
                "≈ ${(bal / 7700.0).fmt(2)} kg masy", color = if (bal > 0) Fc.Danger else Fc.Accent,
            )
            StatTile("W celu (±10%)", "${s.daysInGoal}", Modifier.weight(1f), "z ${s.loggedDays} dni")
            StatTile("Ponad cel", "${s.daysOver}", Modifier.weight(1f), "dni", color = if (s.daysOver > 0) Fc.Fat else Fc.Accent)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Seria", "${s.streak}", Modifier.weight(1f), "dni z rzędu")
            StatTile("Łącznie", "${(s.totalKcal / 1000).fmt(1)}k", Modifier.weight(1f), "kcal zapisanych")
            StatTile("Poczęstunki", s.givenAwayKcal.fmt(), Modifier.weight(1f), "kcal oddanych")
        }

        SectionTitle("Rozkład makro (7 dni, % energii)")
        FcCard(Modifier.fillMaxWidth()) {
            val (p, f, c) = s.macroSplit7
            SplitBar(p.toFloat(), f.toFloat(), c.toFloat())
            Spacer(Modifier.height(8.dp))
            Row {
                LegendDot("Białko ${p.fmt()}%", Fc.Protein, Modifier.weight(1f))
                LegendDot("Tłuszcz ${f.fmt()}%", Fc.Fat, Modifier.weight(1f))
                LegendDot("Węgle ${c.fmt()}%", Fc.Carbs, Modifier.weight(1f))
            }
        }

        SectionTitle("Waga – 90 dni")
        FcCard(Modifier.fillMaxWidth()) {
            val since = System.currentTimeMillis() - 90L * 86_400_000
            val ws = data.weights.filter { it.timestamp >= since }
            if (ws.size < 2) Text("Za mało pomiarów – zważ się na ekranie głównym.", color = Fc.TextDim)
            else {
                val minW = ws.minOf { it.kg }; val maxW = ws.maxOf { it.kg }
                LineChart(ws.map { it.kg - minW + 0.5 }, 0.0, color = Fc.Protein)
                Row(Modifier.padding(top = 6.dp)) {
                    Text("min ${minW.fmt(1)} kg", Modifier.weight(1f), color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
                    Text("max ${maxW.fmt(1)} kg", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
                }
                com.fitcounter.logic.Energy.trend(data.weights)?.let { t ->
                    Text(
                        "Trend 4 tyg.: ${if (t.kgPerWeek > 0) "+" else ""}${t.kgPerWeek.fmt(2)} kg/tydz. · plan: ${paceText(g.weeklyChangeKg)}",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp),
                    )
                    val daily = Stats.dailyTotals(data.entries, data.productsById)
                    com.fitcounter.logic.Energy.autoTune(g, data.weights, daily)?.let { r ->
                        Text("Realne zapotrzebowanie z danych: ≈ ${r.observedTdee.fmt()} kcal (śr. jedzenie ${r.avgIntake.fmt()} kcal)", color = Fc.Accent, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        SectionTitle("Kalorie – 30 dni")
        FcCard(Modifier.fillMaxWidth()) { LineChart(s.month.map { it.n.kcal }, g.kcal) }

        s.maxDay?.let {
            SectionTitle("Rekord")
            Text("Najwięcej: ${it.n.kcal.fmt()} kcal (${it.date.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", PL))})", color = Fc.TextDim)
        }

        if (s.topProducts.isNotEmpty()) {
            SectionTitle("Źródła kalorii – 30 dni")
            FcCard(Modifier.fillMaxWidth()) {
                val max = s.topProducts.first().second
                s.topProducts.forEach { (p, kcal) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 5.dp)) {
                        ProductThumb(p, 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, maxLines = 1)
                            Spacer(Modifier.height(3.dp))
                            androidx.compose.foundation.layout.Box(
                                Modifier.fillMaxWidth((kcal / max).toFloat().coerceIn(0.02f, 1f)).height(4.dp)
                                    .clip(CircleShape).background(Fc.Accent.copy(alpha = 0.7f)),
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text("${kcal.fmt()} kcal", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        TextButton(onClick = { nav.navigate(Routes.HISTORY) }, modifier = Modifier.padding(top = 8.dp)) { Text("Pełna historia wpisów →") }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SplitBar(p: Float, f: Float, c: Float) {
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        val total = (p + f + c).takeIf { it > 0 } ?: return@Canvas
        var x = 0f
        listOf(p to Fc.Protein, f to Fc.Fat, c to Fc.Carbs).forEach { (v, col) ->
            val w = size.width * v / total
            drawRect(col, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Size(w, size.height))
            x += w
        }
    }
}

@Composable
private fun LegendDot(text: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Dot(color); Spacer(Modifier.width(6.dp)); Text(text, style = MaterialTheme.typography.bodySmall)
    }
}
