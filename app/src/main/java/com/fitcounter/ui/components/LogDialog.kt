package com.fitcounter.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.fitcounter.data.ProductKind
import com.fitcounter.logic.PackageUsage
import com.fitcounter.logic.fmt
import com.fitcounter.logic.forGrams
import com.fitcounter.logic.toAmount
import com.fitcounter.ui.theme.Fc

enum class AmountUnit(val label: String) { GRAMS("gramy"), PIECES("sztuki"), PERCENT("% paczki"), PORTIONS("porcje") }

/** Wybór jednostki: gramy / sztuki (gdy produkt ma porcje) / % paczki. */
@Composable
fun UnitSelector(units: List<AmountUnit>, selected: AmountUnit, onSelect: (AmountUnit) -> Unit, modifier: Modifier = Modifier) {
    if (units.size < 2) return
    SingleChoiceSegmentedButtonRow(modifier) {
        units.forEachIndexed { i, u ->
            SegmentedButton(selected = u == selected, onClick = { onSelect(u) }, shape = SegmentedButtonDefaults.itemShape(i, units.size)) { Text(u.label, maxLines = 1) }
        }
    }
}

/** Dostępne jednostki dla produktu. */
fun unitsFor(product: Product, hasPackage: Boolean): List<AmountUnit> = when {
    product.kind == ProductKind.READY_MEAL -> listOf(AmountUnit.PORTIONS)
    else -> buildList {
        add(AmountUnit.GRAMS)
        if (product.pieces > 0) add(AmountUnit.PIECES)
        if (hasPackage || product.packageWeight > 0) add(AmountUnit.PERCENT)
    }
}

/**
 * Okno "ile zjadłem": gramy, sztuki, % paczki (z całości lub z reszty) albo porcje gotowego posiłku.
 * Podgląd kalorii i makro na żywo.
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
    val units = unitsFor(product, usage != null)
    val ready = product.kind == ProductKind.READY_MEAL
    var unit by remember { mutableStateOf(if (ready) AmountUnit.PORTIONS else if (product.pieces > 0) AmountUnit.PIECES else AmountUnit.GRAMS) }
    var fromRemainder by remember { mutableStateOf(true) }
    var text by remember {
        mutableStateOf(
            when {
                ready -> ((initialGrams ?: 100.0) / 100).fmt(1).removeSuffix(",0")
                initialGrams == null -> ""
                product.pieces > 0 -> (initialGrams / product.pieceWeight).fmt(1).removeSuffix(",0")
                else -> initialGrams.fmt()
            }
        )
    }
    var openNew by remember { mutableStateOf(product.kind != ProductKind.BY_WEIGHT) }
    val raw = text.toAmount() ?: 0.0
    val percentBase = if (usage != null && fromRemainder) usage.remaining else pkgWeight
    fun toGrams(v: Double, u: AmountUnit) = when (u) {
        AmountUnit.GRAMS -> v
        AmountUnit.PIECES -> v * product.pieceWeight
        AmountUnit.PERCENT -> v / 100.0 * percentBase
        AmountUnit.PORTIONS -> v * 100.0
    }
    fun fromGrams(g: Double, u: AmountUnit) = when (u) {
        AmountUnit.GRAMS -> g.fmt()
        AmountUnit.PIECES -> if (product.pieceWeight > 0) (g / product.pieceWeight).fmt(1) else ""
        AmountUnit.PERCENT -> if (percentBase > 0) (g / percentBase * 100).fmt(1) else ""
        AmountUnit.PORTIONS -> (g / 100).fmt(1)
    }
    val grams = toGrams(raw, unit)
    val n = product.forGrams(grams)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$title: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (usage != null) {
                    Text(
                        (if (usage.pkg.isOpened) "Otwarta paczka" else "Paczka z zapasu (zostanie otwarta)") +
                            ": zostało ${usage.remaining.fmt()} g z ${usage.pkg.weight.fmt()} g (${(100 - usage.fraction * 100).coerceAtLeast(0.0).fmt()}%)",
                        style = MaterialTheme.typography.bodySmall, color = Fc.TextDim,
                    )
                    PackageBar(usage)
                }
                UnitSelector(units, unit, { u ->
                    val cur = text.toAmount()
                    if (cur != null) text = fromGrams(toGrams(cur, unit), u)
                    unit = u
                }, Modifier.fillMaxWidth())
                if (unit == AmountUnit.PERCENT && usage != null) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        SegmentedButton(selected = !fromRemainder, onClick = {
                            val g = toGrams(raw, unit); fromRemainder = false
                            if (raw > 0 && pkgWeight > 0) text = (g / pkgWeight * 100).fmt(1)
                        }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("z całości") }
                        SegmentedButton(selected = fromRemainder, onClick = {
                            val g = toGrams(raw, unit); fromRemainder = true
                            if (raw > 0 && usage.remaining > 0) text = (g / usage.remaining * 100).fmt(1)
                        }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("z reszty") }
                    }
                }
                NumberField(
                    text, { text = it },
                    label = when (unit) {
                        AmountUnit.GRAMS -> "Waga z wagi kuchennej"
                        AmountUnit.PIECES -> "Ile sztuk / kromek"
                        AmountUnit.PERCENT -> if (usage != null && fromRemainder) "Procent tego, co zostało" else "Procent całej paczki"
                        AmountUnit.PORTIONS -> "Ile porcji"
                    },
                    suffix = when (unit) { AmountUnit.GRAMS -> "g"; AmountUnit.PIECES -> "szt."; AmountUnit.PERCENT -> "%"; AmountUnit.PORTIONS -> "porcji" },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (unit == AmountUnit.PIECES) Text("1 sztuka ≈ ${product.pieceWeight.fmt(1)} g (${product.pieces} w paczce)", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
                if ((unit == AmountUnit.PERCENT || unit == AmountUnit.PIECES) && raw > 0) Text("= ${grams.fmt()} g", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
                MacroPills(n.kcal, n.protein, n.fat, n.carbs)
                if (usage == null && showOpenSwitch && !ready && product.kind != ProductKind.BY_WEIGHT) {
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
