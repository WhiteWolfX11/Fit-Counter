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

    LaunchedEffect(data.loaded) {
        if (data.loaded && !init) {
            val g = data.goals
            kcal = g.kcal.fmt(); protein = g.protein.fmt(); fat = g.fat.fmt(); carbs = g.carbs.fmt()
            fiber = g.fiber.fmt(); sugars = g.sugarsMax.fmt(); salt = g.saltMax.fmt(1)
            init = true
        }
    }

    // Kalkulator zapotrzebowania (Mifflin-St Jeor)
    var male by rememberSaveable { mutableStateOf(true) }
    var age by rememberSaveable { mutableStateOf("30") }
    var weight by rememberSaveable { mutableStateOf("80") }
    var height by rememberSaveable { mutableStateOf("180") }
    var activity by rememberSaveable { mutableIntStateOf(1) }
    var target by rememberSaveable { mutableIntStateOf(1) }
    val activities = listOf("Niska" to 1.35, "Średnia" to 1.55, "Wysoka" to 1.75, "B. wysoka" to 1.95)
    val targets = listOf("Redukcja" to -0.17, "Utrzymanie" to 0.0, "Masa" to 0.1)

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
                        Goals(
                            kcal = kcal.toAmount() ?: 2000.0, protein = protein.toAmount() ?: 0.0, fat = fat.toAmount() ?: 0.0,
                            carbs = carbs.toAmount() ?: 0.0, fiber = fiber.toAmount() ?: 0.0,
                            sugarsMax = sugars.toAmount() ?: 50.0, saltMax = salt.toAmount() ?: 5.0,
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent),
            ) { Text("Zapisz cele", fontWeight = FontWeight.SemiBold) }
        }

        SectionTitle("Kalkulator")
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
            Text("Cel", style = MaterialTheme.typography.labelSmall, color = Fc.TextDim, modifier = Modifier.padding(top = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                targets.forEachIndexed { i, (l, _) -> FilterChip(target == i, { target = i }, { Text(l) }) }
            }
            OutlinedButton(onClick = {
                val w = weight.toAmount() ?: return@OutlinedButton
                val h = height.toAmount() ?: return@OutlinedButton
                val a = age.toAmount() ?: return@OutlinedButton
                val bmr = 10 * w + 6.25 * h - 5 * a + if (male) 5 else -161
                val tdee = bmr * activities[activity].second * (1 + targets[target].second)
                val p = w * (if (target == 0) 2.0 else 1.8)
                val f = tdee * 0.27 / 9
                val c = ((tdee - p * 4 - f * 9) / 4).coerceAtLeast(0.0)
                kcal = (Math.round(tdee / 10) * 10.0).fmt(); protein = p.fmt(); fat = f.fmt(); carbs = c.fmt()
                fiber = (tdee / 1000 * 14).fmt(); sugars = (tdee * 0.1 / 4).fmt(); salt = "5"
                vm.toast("Wyliczono – sprawdź i zapisz cele")
            }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("Wylicz zapotrzebowanie") }
        }

        SectionTitle("Lokalna AI w aplikacji")
        FcCard(Modifier.fillMaxWidth()) {
            Text("• Kod kreskowy – skaner Google ML Kit (offline)", style = MaterialTheme.typography.bodySmall)
            Text("• Etykieta – ML Kit Text Recognition (~4 MB, offline) + własny parser tabeli PL/EN/DE", style = MaterialTheme.typography.bodySmall)
            Text("• Zdjęcie – ML Kit Subject Segmentation (usuwanie tła, offline) + lekkie upiększanie", style = MaterialTheme.typography.bodySmall)
            Text("Modele działają tylko wtedy, gdy robisz zdjęcie – nie zużywają baterii w tle.", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
        }
        TextButton(onClick = { vm.seedDemo() }, modifier = Modifier.padding(top = 8.dp)) { Text("Wczytaj dane demo (tylko gdy baza jest pusta)") }
        Spacer(Modifier.height(24.dp))
    }
}
