package com.fitcounter.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.remember
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitcounter.data.Goals
import com.fitcounter.logic.fmt
import com.fitcounter.logic.Energy
import com.fitcounter.logic.Stats
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import com.fitcounter.logic.toAmount
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.components.FcCard
import com.fitcounter.ui.components.NumberField
import com.fitcounter.ui.components.SectionTitle
import com.fitcounter.ui.theme.Fc

@Composable
fun GoalsScreen(vm: AppViewModel) {
    val data by vm.data.collectAsStateWithLifecycle()
    var kcal by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fiber by rememberSaveable { mutableStateOf("") }
    var sugars by rememberSaveable { mutableStateOf("") }
    var salt by rememberSaveable { mutableStateOf("") }
    var init by rememberSaveable { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<android.net.Uri?>(null) }

    LaunchedEffect(data.loaded) {
        if (data.loaded && !init) {
            val g = data.goals
            kcal = g.kcal.fmt(); protein = g.protein.fmt(); fat = g.fat.fmt(); carbs = g.carbs.fmt()
            fiber = g.fiber.fmt(); sugars = g.sugarsMax.fmt(); salt = g.saltMax.fmt(1)
            init = true
        }
    }

    // Profil i tempo (zapisywane w celach)
    val g0 = data.goals
    var male by rememberSaveable(g0.male) { mutableStateOf(g0.male) }
    var age by rememberSaveable(g0.age) { mutableStateOf(g0.age.toString()) }
    var height by rememberSaveable(g0.heightCm) { mutableStateOf(g0.heightCm.fmt()) }
    var weight by rememberSaveable(data.latestWeight?.kg) { mutableStateOf((data.latestWeight?.kg ?: 80.0).fmt(1)) }
    val activities = listOf("Niska" to 1.35, "Średnia" to 1.55, "Wysoka" to 1.75, "B. wysoka" to 1.95)
    var activity by rememberSaveable(g0.activity) { mutableIntStateOf(activities.indices.minBy { kotlin.math.abs(activities[it].second - g0.activity) }) }
    var pace by rememberSaveable(g0.weeklyChangeKg) { mutableStateOf(g0.weeklyChangeKg.toFloat()) }
    var targetW by rememberSaveable(g0.targetWeightKg) { mutableStateOf(g0.targetWeightKg?.fmt(1) ?: "") }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Cele", style = MaterialTheme.typography.headlineLarge)
        Text("Dzienne zapotrzebowanie – na tej podstawie ekran główny pokazuje, ile jeszcze możesz zjeść.", color = Fc.TextDim)

        SectionTitle("Moje zapotrzebowanie")
        FcCard(Modifier.fillMaxWidth()) {
            NumberField(kcal, { kcal = it }, "Kalorie", Modifier.fillMaxWidth(), suffix = "kcal")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                NumberField(protein, { protein = it }, "Białko", Modifier.weight(1f), suffix = "g")
                NumberField(fat, { fat = it }, "Tłuszcz", Modifier.weight(1f), suffix = "g")
                NumberField(carbs, { carbs = it }, "Węgle", Modifier.weight(1f), suffix = "g")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                NumberField(fiber, { fiber = it }, "Błonnik", Modifier.weight(1f), suffix = "g")
                NumberField(sugars, { sugars = it }, "Cukry max", Modifier.weight(1f), suffix = "g")
                NumberField(salt, { salt = it }, "Sól max", Modifier.weight(1f), suffix = "g")
            }
            val macroKcal = (protein.toAmount() ?: 0.0) * 4 + (carbs.toAmount() ?: 0.0) * 4 + (fat.toAmount() ?: 0.0) * 9
            Text("Makro dają ${macroKcal.fmt()} kcal", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    vm.saveGoals(
                        data.goals.copy(
                            kcal = kcal.toAmount() ?: 2000.0, protein = protein.toAmount() ?: 0.0, fat = fat.toAmount() ?: 0.0,
                            carbs = carbs.toAmount() ?: 0.0, fiber = fiber.toAmount() ?: 0.0,
                            sugarsMax = sugars.toAmount() ?: 50.0, saltMax = salt.toAmount() ?: 5.0,
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent),
            ) { Text("Zapisz cele", fontWeight = FontWeight.SemiBold) }
        }

        SectionTitle("Tempo i kalkulator")
        FcCard(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(male, { male = true }, { Text("Mężczyzna") })
                FilterChip(!male, { male = false }, { Text("Kobieta") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                NumberField(age, { age = it }, "Wiek", Modifier.weight(1f))
                NumberField(weight, { weight = it }, "Waga", Modifier.weight(1f), suffix = "kg")
                NumberField(height, { height = it }, "Wzrost", Modifier.weight(1f), suffix = "cm")
            }
            Text("Aktywność", style = MaterialTheme.typography.labelSmall, color = Fc.TextDim, modifier = Modifier.padding(top = 10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                activities.forEachIndexed { i, (l, _) -> FilterChip(activity == i, { activity = i }, { Text(l) }) }
            }
            val profile = data.goals.copy(
                male = male, age = age.toAmount()?.toInt() ?: 30, heightCm = height.toAmount() ?: 180.0, activity = activities[activity].second,
            )
            val w = weight.toAmount() ?: 80.0
            val formulaTdee = Energy.tdeeFormula(profile, w)
            val daily = remember(data.entries, data.products) { Stats.dailyTotals(data.entries, data.productsById) }
            val tune = remember(data.weights, daily, data.goals) { Energy.autoTune(data.goals, data.weights, daily) }
            val tdee = tune?.observedTdee ?: formulaTdee
            Spacer(Modifier.height(10.dp))
            Text("Zapotrzebowanie ze wzoru: ${formulaTdee.fmt()} kcal", style = MaterialTheme.typography.bodyMedium)
            tune?.let { Text("Z Twoich danych (waga + jedzenie): ≈ ${it.observedTdee.fmt()} kcal", color = Fc.Accent, style = MaterialTheme.typography.bodyMedium) }
            val curKcal = kcal.toAmount() ?: data.goals.kcal
            val curPace = Energy.paceForKcal(tdee, curKcal)
            Text(
                "Przy obecnym celu ${curKcal.fmt()} kcal: " + paceText(curPace),
                color = if (curPace > 0.3) Fc.Fat else Fc.TextDim, style = MaterialTheme.typography.bodySmall,
            )

            Text("Planowane tempo: ${paceText(pace.toDouble())}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
            androidx.compose.material3.Slider(
                value = pace, onValueChange = { pace = (it * 20).roundToInt() / 20f }, valueRange = -1f..0.5f,
                colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = Fc.Accent, activeTrackColor = Fc.Accent, inactiveTrackColor = Fc.Outline),
            )
            val needKcal = Energy.kcalForPace(tdee, pace.toDouble())
            Text("Potrzebujesz ok. ${needKcal.fmt()} kcal dziennie", style = MaterialTheme.typography.bodyMedium)
            if (pace < -0.0 && pace / w * 100 < -1.0) Text("⚠ Ponad 1% masy ciała tygodniowo – zbyt szybko, łatwo stracić mięśnie.", color = Fc.Fat, style = MaterialTheme.typography.bodySmall)
            NumberField(targetW, { targetW = it }, "Waga docelowa (opcjonalnie)", Modifier.fillMaxWidth().padding(top = 8.dp), suffix = "kg")
            val tw = targetW.toAmount()
            if (tw != null && pace != 0f) {
                val weeks = (tw - w) / pace
                if (weeks > 0) Text(
                    "Cel ${tw.fmt(1)} kg osiągniesz za ok. ${weeks.fmt()} tyg. (${java.time.LocalDate.now().plusDays((weeks * 7).toLong()).format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", PL))})",
                    color = Fc.Accent, style = MaterialTheme.typography.bodySmall,
                ) else Text("Przy tym tempie oddalasz się od wagi docelowej.", color = Fc.Fat, style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = {
                val (p, f, c) = Energy.macrosFor(needKcal, w, pace < 0)
                val k = (needKcal / 10).roundToInt() * 10.0
                kcal = k.fmt(); protein = p.fmt(); fat = f.fmt(); carbs = c.fmt()
                fiber = (k / 1000 * 14).fmt(); sugars = (k * 0.1 / 4).fmt()
                vm.saveGoals(
                    profile.copy(
                        kcal = k, protein = Math.round(p).toDouble(), fat = Math.round(f).toDouble(), carbs = Math.round(c).toDouble(),
                        fiber = Math.round(k / 1000 * 14).toDouble(), sugarsMax = Math.round(k * 0.1 / 4).toDouble(),
                        weeklyChangeKg = pace.toDouble(), targetWeightKg = tw,
                    )
                )
                if (data.latestWeight == null || kotlin.math.abs((data.latestWeight?.kg ?: 0.0) - w) > 0.05) vm.addWeight(w)
            }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent)) {
                Text("Ustaw cele według tempa", fontWeight = FontWeight.SemiBold)
            }
        }

        SectionTitle("Automatyczne dostrajanie")
        FcCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Dostrajaj cel kalorii", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Raz w tygodniu aplikacja porównuje zmianę Twojej wagi z tym, co jesz, wylicza realne zapotrzebowanie (uwzględnia aktywność, której nie znamy) i koryguje cel o maks. 150 kcal, żeby utrzymać zaplanowane tempo.",
                        color = Fc.TextDim, style = MaterialTheme.typography.bodySmall,
                    )
                }
                androidx.compose.material3.Switch(data.goals.autoTune, { on -> vm.saveGoals(data.goals.copy(autoTune = on, weeklyChangeKg = pace.toDouble())) })
            }
            Text("Wymaga: ważenia się min. 2× w tygodniu (najlepiej rano) i wpisywania jedzenia w większość dni.", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            data.goals.lastTunedAt?.let { Text("Ostatnie sprawdzenie: ${java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate()}", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall) }
            OutlinedButton(onClick = { vm.maybeAutoTune(force = true) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Dostrój teraz") }
        }

        SectionTitle("Lokalna AI w aplikacji")
        FcCard(Modifier.fillMaxWidth()) {
            Text("• Kod kreskowy – skaner Google ML Kit (offline)", style = MaterialTheme.typography.bodySmall)
            Text("• Etykieta – ML Kit Text Recognition (~4 MB, offline) + własny parser tabeli PL/EN/DE", style = MaterialTheme.typography.bodySmall)
            Text("• Zdjęcie – ML Kit Subject Segmentation (usuwanie tła, offline) + lekkie upiększanie", style = MaterialTheme.typography.bodySmall)
            Text("Modele działają tylko wtedy, gdy robisz zdjęcie – nie zużywają baterii w tle.", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
        }
        SectionTitle("Kopia zapasowa")
        val exportProducts = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let { vm.exportBackup(it, full = false) } }
        val exportFull = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri -> uri?.let { vm.exportBackup(it, full = true) } }
        val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { pendingImport = it } }
        FcCard(Modifier.fillMaxWidth()) {
            Text("Plik ZIP ze zdjęciami. Możesz go zapisać na Dysku Google albo przenieść na inny telefon.", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
            val date = java.time.LocalDate.now().toString()
            OutlinedButton(onClick = { exportFull.launch("fitcounter-kopia-$date.zip") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Eksportuj wszystko (historia, cele, waga)") }
            OutlinedButton(onClick = { exportProducts.launch("fitcounter-produkty-$date.zip") }, modifier = Modifier.fillMaxWidth()) { Text("Eksportuj tylko bazę produktów") }
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Importuj z pliku…") }
        }

        SectionTitle("Aktualizacje")
        FcCard(Modifier.fillMaxWidth()) {
            val preview by vm.previewChannel.collectAsStateWithLifecycle()
            Text("Wersja: build ${com.fitcounter.BuildConfig.VERSION_CODE}", style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Wersje testowe (z otwartych PR)", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                androidx.compose.material3.Switch(preview, { vm.setPreviewChannel(it) })
            }
            OutlinedButton(onClick = { vm.checkForUpdates(manual = true) }, modifier = Modifier.fillMaxWidth()) { Text("Sprawdź teraz") }
        }
        TextButton(onClick = { vm.seedDemo() }, modifier = Modifier.padding(top = 8.dp)) { Text("Wczytaj dane demo (tylko gdy baza jest pusta)") }
        Spacer(Modifier.height(24.dp))
    }

    pendingImport?.let { uri ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Importować kopię?") },
            text = { Text("Pełna kopia ZASTĄPI wszystkie obecne dane (produkty, historię, cele). Plik z samą bazą produktów tylko dopisze nowe produkty.") },
            confirmButton = { TextButton(onClick = { pendingImport = null; vm.importBackup(uri) }) { Text("Importuj") } },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Anuluj") } },
        )
    }
}

fun paceText(kgPerWeek: Double): String = when {
    kotlin.math.abs(kgPerWeek) < 0.03 -> "utrzymanie wagi"
    kgPerWeek < 0 -> "chudnięcie ${(-kgPerWeek).fmt(2)} kg/tydz."
    else -> "przybieranie ${kgPerWeek.fmt(2)} kg/tydz."
}
