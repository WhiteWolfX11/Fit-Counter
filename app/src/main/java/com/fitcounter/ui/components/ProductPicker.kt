package com.fitcounter.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fitcounter.data.Product
import com.fitcounter.logic.fmt
import com.fitcounter.ui.theme.Fc
import java.text.Normalizer

fun String.searchKey(): String =
    Normalizer.normalize(lowercase().replace('ł', 'l'), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

fun List<Product>.filterBy(query: String): List<Product> {
    val q = query.trim().searchKey()
    if (q.isEmpty()) return this
    return filter { p -> p.barcode == query.trim() || "${p.name} ${p.brand}".searchKey().contains(q) }
}

@Composable
fun ProductRow(p: Product, sub: String? = null, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProductThumb(p, 46.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Text(
                sub ?: listOf(p.brand.takeIf { it.isNotBlank() }, "${p.kcal.fmt()} kcal/100 g", "B ${p.protein.fmt(1)} · T ${p.fat.fmt(1)} · W ${p.carbs.fmt(1)}")
                    .filterNotNull().joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = Fc.TextDim, maxLines = 1,
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun ProductPickerDialog(products: List<Product>, onDismiss: () -> Unit, onPick: (Product) -> Unit) {
    var q by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wybierz produkt") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, leadingIcon = { Icon(Icons.Outlined.Search, null) }, placeholder = { Text("Szukaj…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 380.dp).padding(top = 8.dp)) {
                    items(products.filterBy(q), key = { it.id }) { p -> ProductRow(p, onClick = { onPick(p) }) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}
