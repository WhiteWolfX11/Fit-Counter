package com.fitcounter.ui.screens

import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.Routes
import com.fitcounter.ui.components.Pill
import com.fitcounter.ui.components.ProductRow
import com.fitcounter.ui.components.filterBy
import com.fitcounter.ui.theme.Fc

@Composable
fun ProductsScreen(vm: AppViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    var q by rememberSaveable { mutableStateOf("") }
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
                if (data.products.isEmpty()) Text("Brak produktów. Dodaj pierwszy przyciskiem poniżej.", color = Fc.TextDim)
            }
            items(data.products.filterBy(q), key = { it.id }) { p ->
                ProductRow(p, onClick = { nav.navigate(Routes.product(p.id)) }) {
                    if (data.openPackageOf(p.id) != null) Pill("otwarta", Fc.Accent)
                }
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
