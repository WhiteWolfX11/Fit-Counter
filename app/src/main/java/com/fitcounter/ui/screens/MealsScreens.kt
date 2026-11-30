package com.fitcounter.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitcounter.data.Meal
import com.fitcounter.logic.Nutrients
import com.fitcounter.logic.fmt
import com.fitcounter.logic.forGrams
import com.fitcounter.logic.toAmount
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.Routes
import com.fitcounter.ui.components.FcCard
import com.fitcounter.ui.components.MacroPills
import com.fitcounter.ui.components.NumberField
import com.fitcounter.ui.components.PackageBar
import com.fitcounter.ui.components.ProductPickerDialog
import com.fitcounter.ui.components.ProductThumb
import com.fitcounter.ui.theme.Fc

@Composable
fun MealsScreen(vm: AppViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp)) {
            item {
                Text("Posiłki", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "Zapisz stały zestaw produktów w kolejności, w jakiej je ważysz. Aplikacja poda je po kolei – wpisujesz tylko gramy.",
                    color = Fc.TextDim, style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
            }
            if (data.meals.isEmpty()) item { Text("Nie masz jeszcze zapisanych posiłków.", color = Fc.TextDim) }
            items(data.meals, key = { it.id }) { meal ->
                val items = data.itemsOf(meal.id)
                val total = items.fold(Nutrients.ZERO) { acc, it -> data.productsById[it.productId]?.let { p -> acc + p.forGrams(it.grams) } ?: acc }
                FcCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(meal.name, style = MaterialTheme.typography.titleLarge)
                            Text(items.mapNotNull { data.productsById[it.productId]?.name }.joinToString(" → "), color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                        }
                        IconButton(onClick = { nav.navigate(Routes.editMeal(meal.id)) }) { Icon(Icons.Outlined.Edit, "Edytuj") }
                    }
                    Spacer(Modifier.height(8.dp))
                    MacroPills(total.kcal, total.protein, total.fat, total.carbs)
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { nav.navigate(Routes.runMeal(meal.id)) }, enabled = items.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent),
                    ) { Icon(Icons.Outlined.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Jem ten posiłek") }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { nav.navigate(Routes.editMeal(0)) }, icon = { Icon(Icons.Outlined.Add, null) }, text = { Text("Nowy posiłek") },
            containerColor = Fc.Accent, contentColor = Fc.Bg, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

private data class EditItem(val productId: Long, val grams: String)

@Composable
fun MealEditScreen(vm: AppViewModel, nav: NavController, mealId: Long) {
    val data by vm.data.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    val items = remember { mutableStateListOf<EditItem>() }
    var loaded by remember { mutableStateOf(mealId == 0L) }
    var picker by remember { mutableStateOf(false) }

    LaunchedEffect(data.loaded) {
        if (!loaded && data.loaded) {
            data.meals.firstOrNull { it.id == mealId }?.let { name = it.name }
            items.addAll(data.itemsOf(mealId).map { EditItem(it.productId, it.grams.fmt()) })
            loaded = true
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Wstecz") }
            Text(if (mealId == 0L) "Nowy posiłek" else "Edycja posiłku", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            if (mealId != 0L) IconButton(onClick = { vm.deleteMeal(mealId); nav.popBackStack() }) { Icon(Icons.Outlined.Delete, "Usuń") }
        }
        OutlinedTextField(name, { name = it }, label = { Text("Nazwa (np. Owsianka)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Text("Produkty w kolejności ważenia", style = MaterialTheme.typography.labelSmall, color = Fc.TextDim)
        items.forEachIndexed { i, it ->
            val p = data.productsById[it.productId]
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                Text("${i + 1}.", color = Fc.TextDim, modifier = Modifier.width(22.dp))
                ProductThumb(p, 40.dp)
                Spacer(Modifier.width(8.dp))
                Text(p?.name ?: "?", modifier = Modifier.weight(1f), maxLines = 2)
                NumberField(it.grams, { g -> items[i] = it.copy(grams = g) }, "g", Modifier.width(86.dp))
                Column {
                    IconButton(onClick = { if (i > 0) { val x = items.removeAt(i); items.add(i - 1, x) } }, modifier = Modifier.height(28.dp)) { Icon(Icons.Outlined.KeyboardArrowUp, "Wyżej") }
                    IconButton(onClick = { if (i < items.size - 1) { val x = items.removeAt(i); items.add(i + 1, x) } }, modifier = Modifier.height(28.dp)) { Icon(Icons.Outlined.KeyboardArrowDown, "Niżej") }
                }
                IconButton(onClick = { items.removeAt(i) }) { Icon(Icons.Outlined.Delete, "Usuń") }
            }
        }
        OutlinedButton(onClick = { picker = true }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Add, null); Text("Dodaj produkt") }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                vm.launch {
                    vm.saveMeal(Meal(id = mealId, name = name.trim().ifBlank { "Posiłek" }), items.map { it.productId to (it.grams.toAmount() ?: 0.0) })
                    vm.toast("Zapisano posiłek")
                }
                nav.popBackStack()
            },
            enabled = items.isNotEmpty(), modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent),
        ) { Text("Zapisz posiłek", fontWeight = FontWeight.SemiBold) }
    }

    if (picker) ProductPickerDialog(data.products, onDismiss = { picker = false }) { p ->
        picker = false
        items.add(EditItem(p.id, (p.packageWeight.coerceAtMost(100.0)).fmt()))
    }
}

/** Jedzenie zapisanego posiłku krok po kroku – produkty podsuwane w zapisanej kolejności. */
@Composable
fun MealRunScreen(vm: AppViewModel, nav: NavController, mealId: Long) {
    val data by vm.data.collectAsStateWithLifecycle()
    val meal = data.meals.firstOrNull { it.id == mealId }
    val steps = remember { mutableStateListOf<EditItem>() }
    var step by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var changed by remember { mutableStateOf(false) }
    var saveTemplate by remember { mutableStateOf(true) }
    var picker by remember { mutableStateOf(false) }
    val logged = remember { mutableStateListOf<Pair<Long, Double>>() }

    LaunchedEffect(data.loaded) {
        if (steps.isEmpty() && data.loaded) steps.addAll(data.itemsOf(mealId).map { EditItem(it.productId, it.grams.fmt()) })
    }
    if (meal == null || steps.isEmpty()) return

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Wstecz") }
            Text(meal.name, style = MaterialTheme.typography.headlineMedium)
        }
        LinearProgressIndicator(progress = { step.toFloat() / steps.size }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), color = Fc.Accent)

        if (step < steps.size) {
            val cur = steps[step]
            val p = data.productsById[cur.productId]
            Text("Krok ${step + 1} z ${steps.size} – połóż na wadze i wpisz wagę", color = Fc.TextDim)
            Spacer(Modifier.height(12.dp))
            FcCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProductThumb(p, 72.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p?.name ?: "?", style = MaterialTheme.typography.titleLarge)
                        val pkg = data.openPackageOf(cur.productId)
                        if (pkg != null) {
                            val u = data.usage(pkg)
                            Text("w paczce zostało ${u.remaining.fmt()} g", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(4.dp)); PackageBar(u, height = 5.dp)
                        } else Text("brak otwartej paczki – zostanie rozpoczęta", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(12.dp))
                NumberField(cur.grams, { steps[step] = cur.copy(grams = it); changed = true }, "Ile gram?", Modifier.fillMaxWidth(), suffix = "g")
                p?.let { val n = it.forGrams(cur.grams.toAmount() ?: 0.0); Spacer(Modifier.height(8.dp)); MacroPills(n.kcal, n.protein, n.fat, n.carbs) }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { step++ }, modifier = Modifier.weight(1f)) { Text("Pomiń") }
                FilledTonalButton(onClick = { picker = true }, modifier = Modifier.weight(1f)) { Icon(Icons.Outlined.SwapHoriz, null); Text("Zamień") }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val g = cur.grams.toAmount() ?: 0.0
                    if (g <= 0) { step++; return@Button }
                    busy = true
                    vm.launch {
                        val ok = vm.logFood(cur.productId, g, openNewIfNone = true)
                        busy = false
                        if (ok) { logged += cur.productId to g; step++ }
                    }
                },
                enabled = !busy, modifier = Modifier.fillMaxWidth().height(54.dp), colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent),
            ) { Text(if (step == steps.size - 1) "Dodaj i zakończ" else "Dodaj i dalej", fontWeight = FontWeight.SemiBold) }
        } else {
            Text("Gotowe! Dodano ${logged.size} produktów.", style = MaterialTheme.typography.titleLarge)
            val total = logged.fold(Nutrients.ZERO) { acc, (id, g) -> data.productsById[id]?.let { acc + it.forGrams(g) } ?: acc }
            Spacer(Modifier.height(8.dp))
            MacroPills(total.kcal, total.protein, total.fat, total.carbs)
            if (changed) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                    Checkbox(saveTemplate, { saveTemplate = it })
                    Text("Zapisz zmienione gramy/produkty w posiłku")
                }
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = {
                if (changed && saveTemplate) vm.launch { vm.saveMeal(meal, steps.map { it.productId to (it.grams.toAmount() ?: 0.0) }) }
                nav.popBackStack()
            }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent)) { Text("Zamknij") }
        }
    }

    if (picker) ProductPickerDialog(data.products, onDismiss = { picker = false }) { p ->
        picker = false
        steps[step] = steps[step].copy(productId = p.id)
        changed = true
    }
}
