package com.fitcounter.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.Routes
import com.fitcounter.ui.components.Pill
import com.fitcounter.ui.components.ProductRow
import com.fitcounter.ui.components.GradeBadge
import com.fitcounter.logic.ProductScore
import com.fitcounter.ui.components.filterBy
import com.fitcounter.ui.theme.Fc
import com.fitcounter.ui.components.SectionTitle
import com.fitcounter.logic.fmt
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow

@Composable
fun ProductsScreen(vm: AppViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 96.dp)) {
            item {
                Text("Produkty", style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    q, { q = it }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    placeholder = { Text("Szukaj po nazwie lub kodzie") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(tab == 0, { tab = 0 }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Mam w domu") }
                    SegmentedButton(tab == 1, { tab = 1 }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Baza produktów") }
                }
                Spacer(Modifier.height(8.dp))
                if (data.products.isEmpty()) Text("Brak produktów. Dodaj pierwszy przyciskiem poniżej.", color = Fc.TextDim)
            }
            val list = data.products.filter { !it.isReadyMeal }.filterBy(q)
            if (tab == 1) {
                items(list, key = { it.id }) { p ->
                    val n = data.instancesOf(p.id).size
                    val grade = remember(p) { ProductScore.nutriGrade(ProductScore.nutriScorePoints(p)) }
                    ProductRow(p, onClick = { nav.navigate(Routes.product(p.id)) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (n > 0) { Pill("w domu: $n", Fc.Accent); Spacer(Modifier.width(6.dp)) }
                            GradeBadge(grade)
                        }
                    }
                }
            } else {
                val ids = list.map { it.id }.toSet()
                val inst = data.packages.filter { it.isOpen && it.productId in ids }
                val opened = inst.filter { it.isOpened }.sortedBy { it.expiresAt ?: Long.MAX_VALUE }
                val stock = inst.filter { !it.isOpened }.sortedBy { it.expiresAt ?: Long.MAX_VALUE }
                if (inst.isEmpty()) item {
                    Text("Nie masz nic w zapasie. Wejdź w produkt i dodaj zakup (z datą ważności), albo rozpocznij paczkę.", color = Fc.TextDim)
                }
                if (opened.isNotEmpty()) item { SectionTitle("Otwarte (${opened.size})") }
                items(opened, key = { "o" + it.id }) { pkg -> InstanceRow(data, pkg) { nav.navigate(Routes.product(pkg.productId)) } }
                if (stock.isNotEmpty()) item { SectionTitle("W zapasie (${stock.size})") }
                items(stock, key = { "s" + it.id }) { pkg -> InstanceRow(data, pkg) { nav.navigate(Routes.product(pkg.productId)) } }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { nav.navigate(Routes.editProduct()) },
            icon = { Icon(Icons.Outlined.Add, null) }, text = { Text("Nowy produkt") },
            containerColor = Fc.Accent, contentColor = Fc.Bg,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
}

@Composable
fun InstanceRow(data: com.fitcounter.ui.AppData, pkg: com.fitcounter.data.FoodPackage, onClick: () -> Unit) {
    val p = data.productsById[pkg.productId] ?: return
    val u = data.usage(pkg)
    val sub = listOfNotNull(
        if (pkg.isOpened) "zostało ${u.remaining.fmt()} g" else "${pkg.weight.fmt()} g",
        com.fitcounter.ui.components.expiryText(pkg.expiresAt),
    ).joinToString(" · ")
    ProductRow(p, sub = sub, onClick = onClick) {
        pkg.expiresAt?.let { e ->
            val d = com.fitcounter.ui.components.daysLeft(e)
            if (d <= 2) Pill(if (d < 0) "po terminie" else "${d} d", com.fitcounter.ui.components.expiryColor(e))
        }
    }
}
