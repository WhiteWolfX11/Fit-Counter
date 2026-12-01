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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitcounter.data.Product
import com.fitcounter.logic.Candidate
import com.fitcounter.logic.Nutrients
import com.fitcounter.logic.Recommender
import com.fitcounter.logic.Suggestion
import com.fitcounter.logic.asNutrients
import com.fitcounter.logic.fmt
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.Routes
import com.fitcounter.ui.components.AmountDialog
import com.fitcounter.ui.components.FcCard
import com.fitcounter.ui.components.MacroPills
import com.fitcounter.ui.components.Pill
import com.fitcounter.ui.components.ProductRow
import com.fitcounter.ui.theme.Fc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SuggestScreen(vm: AppViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    val goal = data.goals.asNutrients()
    val eaten = data.totalsFor(LocalDate.now())
    val remaining = Nutrients(
        kcal = goal.kcal - eaten.kcal, protein = goal.protein - eaten.protein,
        fat = goal.fat - eaten.fat, carbs = goal.carbs - eaten.carbs,
    )
    var results by remember { mutableStateOf<List<Suggestion>?>(null) }
    var pick by remember { mutableStateOf<Pair<Product, Double>?>(null) }

    LaunchedEffect(data.entries, data.products, data.goals) {
        val candidates = data.products.filter { !it.isReadyMeal }.map { p ->
            val pkg = data.openPackageOf(p.id)
            if (pkg != null) Candidate(p, data.usage(pkg).remaining, true)
            else Candidate(p, if (p.packageWeight > 0) minOf(p.packageWeight, 400.0) else 300.0, false)
        }
        results = withContext(Dispatchers.Default) { Recommender.suggest(remaining, goal, candidates) }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Wstecz") }
                Text("Co zjeść?", style = MaterialTheme.typography.headlineMedium)
            }
            FcCard(Modifier.fillMaxWidth().padding(bottom = 12.dp), onClick = { nav.navigate(Routes.CHEF) }) {
                Text("✨ Asystent kuchenny (AI)", style = MaterialTheme.typography.titleMedium)
                Text("Co ugotować z tego, co masz w domu, albo co dokupić – lokalny model Gemma.", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
            }
            Text("Do celu brakuje:", color = Fc.TextDim)
            Spacer(Modifier.height(6.dp))
            MacroPills(remaining.kcal.coerceAtLeast(0.0), remaining.protein.coerceAtLeast(0.0), remaining.fat.coerceAtLeast(0.0), remaining.carbs.coerceAtLeast(0.0))
            Spacer(Modifier.height(8.dp))
            Text(
                "Algorytm sprawdza pojedyncze produkty i ich kombinacje (do 3) i dobiera gramy tak, żeby jak najdokładniej domknąć kalorie i makro. Otwarte paczki mają lekki priorytet.",
                color = Fc.TextDim, style = MaterialTheme.typography.bodySmall,
            )
        }
        val r = results
        when {
            r == null -> item { CircularProgressIndicator(Modifier.padding(24.dp), color = Fc.Accent) }
            remaining.kcal < 40 -> item { Text("Cel kaloryczny na dziś jest osiągnięty 🎉", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 24.dp)) }
            r.isEmpty() -> item { Text("Dodaj więcej produktów, żeby dostać propozycje.", color = Fc.TextDim, modifier = Modifier.padding(top = 24.dp)) }
            else -> items(r) { s ->
                FcCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (s.items.size == 1) "Jeden produkt" else "Zestaw ${s.items.size} produktów", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Pill("dopasowanie ${s.matchPercent}%", if (s.matchPercent > 80) Fc.Accent else Fc.Fat)
                    }
                    s.items.forEach { (p, g) ->
                        ProductRow(p, sub = "${g.fmt()} g · ${(p.kcal * g / 100).fmt()} kcal", onClick = { pick = p to g }) {
                            TextButton(onClick = { pick = p to g }) { Text("Zjem") }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Razem:", style = MaterialTheme.typography.labelSmall, color = Fc.TextDim)
                    MacroPills(s.total.kcal, s.total.protein, s.total.fat, s.total.carbs, Modifier.padding(top = 4.dp))
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    pick?.let { (p, g) ->
        val pkg = data.openPackageOf(p.id)
        AmountDialog(p, pkg?.let { data.usage(it) }, "Zjedzone", "Dodaj", initialGrams = g, onDismiss = { pick = null }) { grams, openNew ->
            vm.launch { if (vm.logFood(p.id, grams, openNew)) { pick = null; vm.toast("Dodano ${p.name}") } }
        }
    }
}
