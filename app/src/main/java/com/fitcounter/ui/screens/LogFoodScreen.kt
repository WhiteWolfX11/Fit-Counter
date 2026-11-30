package com.fitcounter.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitcounter.ai.BarcodeScanner
import com.fitcounter.data.Product
import com.fitcounter.logic.fmt
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.Routes
import com.fitcounter.ui.components.AmountDialog
import com.fitcounter.ui.components.Pill
import com.fitcounter.ui.components.ProductRow
import com.fitcounter.ui.components.SectionTitle
import com.fitcounter.ui.components.filterBy
import com.fitcounter.ui.theme.Fc
import kotlinx.coroutines.launch

/** Szybkie dodawanie: zważ → znajdź produkt (nazwa/kod) → wpisz gramy. */
@Composable
fun LogFoodScreen(vm: AppViewModel, nav: NavController, preselectId: Long) {
    val data by vm.data.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by rememberSaveable { mutableStateOf("") }
    var selected by remember { mutableStateOf<Product?>(null) }
    var notFoundCode by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(preselectId, data.loaded) {
        if (preselectId != 0L && data.loaded && selected == null) selected = data.productsById[preselectId]
    }
    LaunchedEffect(Unit) { if (preselectId == 0L) runCatching { focus.requestFocus() } }

    fun scan() = scope.launch {
        try {
            val code = BarcodeScanner.scan(context) ?: return@launch
            val p = vm.productByBarcode(code)
            if (p != null) selected = p else notFoundCode = code
        } catch (t: Throwable) {
            vm.toast("Skaner niedostępny: ${t.message ?: "błąd"}")
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Wstecz") }
                Text("Co zjadłeś?", style = MaterialTheme.typography.headlineMedium)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    q, { q = it }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    placeholder = { Text("Nazwa produktu lub kod") }, singleLine = true,
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                Spacer(Modifier.width(8.dp))
                FilledTonalIconButton(onClick = { scan() }, modifier = Modifier.height(56.dp).width(56.dp)) {
                    Icon(Icons.Outlined.QrCodeScanner, "Skanuj kod")
                }
            }
        }

        val filtered = data.products.filterBy(q)
        if (q.isBlank()) {
            val openIds = data.openPackages.map { it.productId }.toSet()
            val open = data.products.filter { it.id in openIds }
            val recent = data.recentProductIds.mapNotNull { data.productsById[it] }.filter { it.id !in openIds }
            if (open.isNotEmpty()) {
                item { SectionTitle("Rozpoczęte paczki") }
                items(open, key = { "o" + it.id }) { p ->
                    val u = data.usage(data.openPackageOf(p.id)!!)
                    ProductRow(p, sub = "zostało ${u.remaining.fmt()} g · ${p.kcal.fmt()} kcal/100 g", onClick = { selected = p }) { Pill("otwarta", Fc.Accent) }
                }
            }
            if (recent.isNotEmpty()) {
                item { SectionTitle("Ostatnio") }
                items(recent, key = { "r" + it.id }) { p -> ProductRow(p, onClick = { selected = p }) }
            }
            item { SectionTitle("Wszystkie produkty") }
        }
        items(filtered, key = { "a" + it.id }) { p -> ProductRow(p, onClick = { selected = p }) }
        if (filtered.isEmpty()) {
            item {
                Text("Nie znaleziono produktu.", color = Fc.TextDim)
                TextButton(onClick = { nav.navigate(Routes.editProduct(barcode = q.trim().takeIf { it.all(Char::isDigit) }.orEmpty())) }) { Text("Dodaj nowy produkt") }
            }
        }
    }

    selected?.let { p ->
        val pkg = data.openPackageOf(p.id)
        AmountDialog(p, pkg?.let { data.usage(it) }, "Zjedzone", "Dodaj", onDismiss = { selected = null }) { grams, openNew ->
            vm.launch {
                if (vm.logFood(p.id, grams, openNew)) {
                    vm.toast("Dodano ${grams.fmt()} g – ${p.name}")
                    selected = null
                    q = ""
                }
                // false = użytkownik chce poprawić ilość – okno zostaje otwarte
            }
        }
    }

    notFoundCode?.let { code ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { notFoundCode = null },
            title = { Text("Nowy produkt") },
            text = { Text("Kodu $code nie ma jeszcze w bazie. Dodać produkt? Aplikacja poprosi o zdjęcie etykiety i paczki.") },
            confirmButton = { TextButton(onClick = { notFoundCode = null; nav.navigate(Routes.editProduct(barcode = code)) }) { Text("Dodaj") } },
            dismissButton = { TextButton(onClick = { notFoundCode = null }) { Text("Anuluj") } },
        )
    }
}
