package com.fitcounter.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Scale
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitcounter.data.FoodPackage
import com.fitcounter.logic.Stats
import com.fitcounter.logic.fmt
import com.fitcounter.logic.toAmount
import androidx.compose.material.icons.outlined.MonitorWeight
import com.fitcounter.logic.forGrams
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.Routes
import com.fitcounter.ui.components.AmountDialog
import com.fitcounter.ui.components.BarChart
import com.fitcounter.ui.components.CalorieRing
import com.fitcounter.ui.components.FcCard
import com.fitcounter.ui.components.MacroBar
import com.fitcounter.ui.components.PackageBar
import com.fitcounter.ui.components.ProductThumb
import com.fitcounter.ui.components.SectionTitle
import com.fitcounter.ui.components.StatTile
import com.fitcounter.ui.theme.Fc
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

val PL: Locale = Locale("pl", "PL")

@Composable
fun HomeScreen(vm: AppViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val eaten = data.totalsFor(today)
    val g = data.goals
    val scope = rememberCoroutineScope()
    var quickPkg by remember { mutableStateOf<FoodPackage?>(null) }
    val stats = remember(data.entries, data.products, g.kcal) { Stats.summary(data.entries, data.productsById, g.kcal) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Text(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PL)).replaceFirstChar { it.uppercase() }, color = Fc.TextDim)
            Text("Twój dzień", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(14.dp))
            FcCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CalorieRing(eaten.kcal, g.kcal)
                    Spacer(Modifier.width(16.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        KcalLine("Zjedzone", "${eaten.kcal.fmt()} kcal", Fc.Accent)
                        KcalLine("Cel", "${g.kcal.fmt()} kcal", MaterialTheme.colorScheme.onBackground)
                        KcalLine("Białko", "${eaten.protein.fmt()} / ${g.protein.fmt()} g", Fc.Protein)
                    }
                }
                Spacer(Modifier.height(12.dp))
                MacroBar("Białko", eaten.protein, g.protein, Fc.Protein)
                Spacer(Modifier.height(10.dp))
                MacroBar("Tłuszcz", eaten.fat, g.fat, Fc.Fat)
                Spacer(Modifier.height(10.dp))
                MacroBar("Węglowodany", eaten.carbs, g.carbs, Fc.Carbs)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MacroBar("Błonnik", eaten.fiber, g.fiber, Fc.Fiber, Modifier.weight(1f), compact = true)
                    MacroBar("Cukry", eaten.sugars, g.sugarsMax, Fc.Fat, Modifier.weight(1f), isLimit = true, compact = true)
                    MacroBar("Sól", eaten.salt, g.saltMax, Fc.Given, Modifier.weight(1f), isLimit = true, compact = true)
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { nav.navigate(Routes.log()) }, modifier = Modifier.weight(1.3f).height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent),
                ) { Icon(Icons.Outlined.Scale, null); Spacer(Modifier.width(6.dp)); Text("Zważyłem – dodaj", fontWeight = FontWeight.SemiBold) }
                FilledTonalButton(onClick = { nav.navigate(Routes.SUGGEST) }, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Outlined.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text("Co zjeść?")
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { nav.navigate(Routes.editProduct()) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Icon(Icons.Outlined.DocumentScanner, null); Spacer(Modifier.width(6.dp)); Text("Nowy produkt (kod + zdjęcie etykiety)")
            }
        }

        if (data.loaded && data.products.isEmpty()) {
            item {
                Spacer(Modifier.height(16.dp))
                FcCard(Modifier.fillMaxWidth()) {
                    Text("Zacznij od dodania produktu", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Zeskanuj kod kreskowy, zrób zdjęcie tabeli wartości odżywczych i zdjęcie paczki – resztę zrobi lokalna AI. " +
                            "Możesz też wczytać przykładowe dane, żeby obejrzeć aplikację.",
                        color = Fc.TextDim, style = MaterialTheme.typography.bodyMedium,
                    )
                    TextButton(onClick = { vm.seedDemo() }) { Text("Wczytaj dane demo") }
                }
            }
        }

        val expiring = data.packages.filter { it.isOpen && it.expiresAt != null && com.fitcounter.ui.components.daysLeft(it.expiresAt) <= 2 }
            .sortedBy { it.expiresAt }
        if (expiring.isNotEmpty()) {
            item { SectionTitle("Kończy się termin (${expiring.size})") }
            items(expiring, key = { "x" + it.id }) { pkg -> InstanceRow(data, pkg) { nav.navigate(Routes.product(pkg.productId)) } }
        }

        val open = data.openPackages
        if (open.isNotEmpty()) {
            item { SectionTitle("Rozpoczęte paczki (${open.size})") }
            items(open, key = { it.id }) { pkg ->
                val product = data.productsById[pkg.productId] ?: return@items
                val u = data.usage(pkg)
                FcCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onClick = { nav.navigate(Routes.product(product.id)) }, padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ProductThumb(product, 56.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(product.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text(
                                "zostało ${u.remaining.fmt()} g · ${(100 - u.fraction * 100).coerceAtLeast(0.0).fmt()}%",
                                style = MaterialTheme.typography.bodySmall, color = Fc.TextDim,
                            )
                            Spacer(Modifier.height(6.dp))
                            PackageBar(u)
                        }
                        IconButton(onClick = { quickPkg = pkg }) { Icon(Icons.Outlined.AddCircle, "Dodaj porcję", tint = Fc.Accent) }
                    }
                }
            }
        }

        item {
            SectionTitle("Waga")
            WeightCard(vm, data)
        }

        item {
            SectionTitle("Ostatnie 7 dni") { TextButton(onClick = { nav.navigate(Routes.STATS) }) { Text("Więcej") } }
            FcCard(Modifier.fillMaxWidth()) {
                BarChart(
                    stats.week.map { it.n.kcal },
                    stats.week.map { it.date.dayOfWeek.getDisplayName(TextStyle.SHORT, PL) },
                    g.kcal,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile("Średnio / dzień", "${stats.avg7.kcal.fmt()}", Modifier.weight(1f), "kcal (7 dni)")
                StatTile(
                    "Bilans tygodnia", (if (stats.weekBalanceKcal > 0) "+" else "") + stats.weekBalanceKcal.fmt(), Modifier.weight(1f),
                    "kcal vs cel", color = if (stats.weekBalanceKcal > 0) Fc.Danger else Fc.Accent,
                )
                StatTile("Seria", "${stats.streak}", Modifier.weight(1f), "dni z wpisami")
            }
        }

        val todays = data.entriesFor(today)
        item { SectionTitle("Dzisiejsze wpisy") { TextButton(onClick = { nav.navigate(Routes.HISTORY) }) { Text("Historia") } } }
        if (todays.isEmpty()) item { Text("Brak wpisów – połóż coś na wadze i kliknij „Zważyłem – dodaj”.", color = Fc.TextDim) }
        items(groupEntries(todays, data).take(10), key = { it.key }) { item -> LogItemRow(item, data) }
        item { Spacer(Modifier.height(24.dp)) }
    }

    quickPkg?.let { pkg ->
        val product = data.productsById[pkg.productId]
        if (product != null) {
            AmountDialog(product, data.usage(pkg), "Zjedzone", "Dodaj", onDismiss = { quickPkg = null }) { grams, _ ->
                quickPkg = null
                vm.eatFromPackage(pkg.id, grams)
            }
        }
    }
}

@Composable
private fun KcalLine(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Fc.TextDim)
        Text(value, style = MaterialTheme.typography.titleMedium, color = color)
    }
}

@Composable
fun EntryRow(e: com.fitcounter.data.Entry, product: com.fitcounter.data.Product?, trailing: (@Composable () -> Unit)? = null) {
    val n = product?.forGrams(e.grams)
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        ProductThumb(product, 40.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(product?.name ?: "(usunięty produkt)", maxLines = 1)
            val kindLabel = when (e.kind) {
                com.fitcounter.data.EntryKind.GIVEN -> " · poczęstunek"
                com.fitcounter.data.EntryKind.REMAINDER -> " · reszta paczki"
                com.fitcounter.data.EntryKind.WASTED -> " · wyrzucone"
                else -> ""
            }
            Text(
                java.time.Instant.ofEpochMilli(e.timestamp).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
                    .format(DateTimeFormatter.ofPattern("HH:mm")) +
                    (if (product?.isReadyMeal == true) " · ${(e.grams / 100).fmt(1)} porcji" else " · ${e.grams.fmt()} g") + kindLabel,
                style = MaterialTheme.typography.bodySmall, color = Fc.TextDim,
            )
        }
        val counts = com.fitcounter.data.EntryKind.countsAsEaten(e.kind)
        Text(
            if (n != null) (if (counts) "" else "(") + "${n.kcal.fmt()} kcal" + (if (counts) "" else ")") else "",
            color = if (counts) Fc.Accent else Fc.TextDim, fontWeight = FontWeight.SemiBold,
        )
        trailing?.invoke()
    }
}

@Composable
fun WeightCard(vm: AppViewModel, data: com.fitcounter.ui.AppData) {
    var dialog by remember { mutableStateOf(false) }
    val last = data.latestWeight
    val trend = remember(data.weights) { com.fitcounter.logic.Energy.trend(data.weights) }
    FcCard(Modifier.fillMaxWidth(), onClick = { dialog = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (last != null) "${last.kg.fmt(1)} kg" else "Brak pomiaru", style = MaterialTheme.typography.titleLarge)
                Text(
                    when {
                        last == null -> "Zważ się, żeby śledzić postępy i dostrajać cele"
                        trend != null -> "trend: " + (if (trend.kgPerWeek > 0) "+" else "") + "${trend.kgPerWeek.fmt(2)} kg/tydz. · " +
                            "ostatnio ${java.time.Instant.ofEpochMilli(last.timestamp).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofPattern("d.MM"))}"
                        else -> "ostatnio ${java.time.Instant.ofEpochMilli(last.timestamp).atZone(java.time.ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofPattern("d.MM"))}"
                    },
                    color = Fc.TextDim, style = MaterialTheme.typography.bodySmall,
                )
                data.goals.targetWeightKg?.let { t -> if (last != null) Text("do celu ${t.fmt(1)} kg: ${(last.kg - t).let { if (it > 0) "−" + it.fmt(1) else "+" + (-it).fmt(1) }} kg", color = Fc.Accent, style = MaterialTheme.typography.bodySmall) }
            }
            FilledTonalButton(onClick = { dialog = true }) { Icon(Icons.Outlined.MonitorWeight, null); Spacer(Modifier.width(6.dp)); Text("Zważ się") }
        }
    }
    if (dialog) {
        var kg by remember { mutableStateOf(last?.kg?.fmt(1) ?: "") }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { dialog = false },
            title = { Text("Dzisiejsza waga") },
            text = {
                Column {
                    com.fitcounter.ui.components.NumberField(kg, { kg = it }, "Waga", suffix = "kg")
                    Text("Najlepiej rano, na czczo – wtedy trend jest najdokładniejszy.", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = { TextButton(onClick = { kg.toAmount()?.let { vm.addWeight(it) }; dialog = false }) { Text("Zapisz") } },
            dismissButton = { TextButton(onClick = { dialog = false }) { Text("Anuluj") } },
        )
    }
}
