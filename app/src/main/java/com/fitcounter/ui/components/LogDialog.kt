package com.fitcounter.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import com.fitcounter.logic.PackageUsage
import com.fitcounter.logic.fmt
import com.fitcounter.logic.forGrams
import com.fitcounter.logic.toAmount
import com.fitcounter.ui.theme.Fc

/**
 * Okno "ile zjadłem": gramy albo % paczki, podgląd kalorii i makro na żywo.
 * @param title np. "Zjedzone" albo "Poczęstunek"
 */
@Composable
fun AmountDialog(
    product: Product,
    usage: PackageUsage?,
    title: String,
    confirmLabel: String,
    initialGrams: Double? = null,
    showOpenSwitch: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (grams: Double, openNew: Boolean) -> Unit,
) {
    val pkgWeight = usage?.pkg?.weight ?: product.packageWeight
    var percent by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(initialGrams?.fmt() ?: "") }
    var openNew by remember { mutableStateOf(true) }
    val raw = text.toAmount() ?: 0.0
    val grams = if (percent) raw / 100.0 * pkgWeight else raw
    val n = product.forGrams(grams)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$title: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (usage != null) {
                    Text(
                        "Otwarta paczka: zostało ${usage.remaining.fmt()} g z ${usage.pkg.weight.fmt()} g (${(100 - usage.fraction * 100).coerceAtLeast(0.0).fmt()}%)",
                        style = MaterialTheme.typography.bodySmall, color = Fc.TextDim,
                    )
                    PackageBar(usage)
                }
                UnitToggle(percent, { p ->
                    // przelicz wpisaną wartość przy zmianie jednostki
                    val cur = text.toAmount()
                    if (cur != null && pkgWeight > 0) text = if (p) (cur / pkgWeight * 100).fmt(1) else (cur / 100 * pkgWeight).fmt()
                    percent = p
                }, Modifier.fillMaxWidth())
                NumberField(
                    text, { text = it },
                    label = if (percent) "Procent paczki" else "Waga z wagi kuchennej",
                    suffix = if (percent) "%" else "g",
                    modifier = Modifier.fillMaxWidth(),
                )
                if (percent && raw > 0) Text("= ${grams.fmt()} g", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
                if (usage != null && usage.remaining > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.25, 0.5, 1.0).forEach { f ->
                            AssistChip(onClick = {
                                val g = usage.remaining * f
                                text = if (percent) (g / pkgWeight * 100).fmt(1) else g.fmt()
                            }, label = { Text(if (f == 1.0) "reszta" else "${(f * 100).toInt()}% reszty") })
                        }
                    }
                }
                MacroPills(n.kcal, n.protein, n.fat, n.carbs)
                if (usage == null && showOpenSwitch) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Rozpocznij paczkę", style = MaterialTheme.typography.bodyMedium)
                            Text("${pkgWeight.fmt()} g – będzie widoczna na ekranie głównym", style = MaterialTheme.typography.bodySmall, color = Fc.TextDim)
                        }
                        Switch(openNew, { openNew = it })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = grams > 0, onClick = { onConfirm(grams, openNew && showOpenSwitch) }) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}
