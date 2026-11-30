package com.fitcounter.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitcounter.data.Entry
import com.fitcounter.logic.fmt
import com.fitcounter.logic.toAmount
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.components.MacroPills
import com.fitcounter.ui.components.NumberField
import com.fitcounter.ui.theme.Fc
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun HistoryScreen(vm: AppViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    var dayOffset by rememberSaveable { mutableStateOf(0L) }
    val date = LocalDate.now().minusDays(dayOffset)
    val entries = data.entriesFor(date)
    val total = data.totalsFor(date)
    var editing by remember { mutableStateOf<Entry?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Wstecz") }
                Text("Historia", style = MaterialTheme.typography.headlineMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { dayOffset++ }) { Icon(Icons.Outlined.ChevronLeft, "Poprzedni dzień") }
                Text(
                    if (dayOffset == 0L) "Dziś" else date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", PL)),
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { if (dayOffset > 0) dayOffset-- }, enabled = dayOffset > 0) { Icon(Icons.Outlined.ChevronRight, "Następny dzień") }
            }
            MacroPills(total.kcal, total.protein, total.fat, total.carbs)
            Spacer(Modifier.height(10.dp))
            if (entries.isEmpty()) Text("Brak wpisów tego dnia.", color = Fc.TextDim)
        }
        items(groupEntries(entries, data), key = { it.key }) { item ->
            LogItemRow(
                item, data,
                trailingFor = { e ->
                    IconButton(onClick = { editing = e }) { Icon(Icons.Outlined.Edit, "Edytuj", tint = Fc.TextDim) }
                    IconButton(onClick = { vm.deleteEntry(e) }) { Icon(Icons.Outlined.Delete, "Usuń", tint = Fc.TextDim) }
                },
                onDeleteMeal = { vm.deleteMealLog(it.id) },
            )
        }
    }

    editing?.let { e ->
        var g by remember(e.id) { mutableStateOf(e.grams.fmt()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Popraw ilość") },
            text = { NumberField(g, { g = it }, "Gramy", suffix = "g") },
            confirmButton = { TextButton(onClick = { g.toAmount()?.let { vm.updateEntry(e.copy(grams = it)) }; editing = null }) { Text("Zapisz") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Anuluj") } },
        )
    }
}
