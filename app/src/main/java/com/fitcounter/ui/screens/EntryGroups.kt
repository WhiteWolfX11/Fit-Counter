package com.fitcounter.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.RestaurantMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitcounter.data.Entry
import com.fitcounter.data.EntryKind
import com.fitcounter.data.MealLog
import com.fitcounter.logic.Nutrients
import com.fitcounter.logic.fmt
import com.fitcounter.logic.forGrams
import com.fitcounter.ui.AppData
import com.fitcounter.ui.components.FcCard
import com.fitcounter.ui.components.MacroPills
import com.fitcounter.ui.theme.Fc
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Element dziennika: pojedynczy wpis albo cały posiłek. */
sealed class LogItem(val time: Long, val key: String) {
    class Single(val entry: Entry) : LogItem(entry.timestamp, "e${entry.id}")
    class MealGroup(val log: MealLog, val entries: List<Entry>) : LogItem(entries.maxOfOrNull { it.timestamp } ?: log.timestamp, "m${log.id}")
}

/** Grupuje wpisy posiłków (mealLogId) w jedną pozycję, najnowsze na górze. */
fun groupEntries(entries: List<Entry>, data: AppData): List<LogItem> {
    val (inMeals, singles) = entries.partition { it.mealLogId != null && data.mealLogsById.containsKey(it.mealLogId) }
    val groups = inMeals.groupBy { it.mealLogId!! }.map { (id, list) -> LogItem.MealGroup(data.mealLogsById.getValue(id), list.sortedBy { it.timestamp }) }
    return (singles.map { LogItem.Single(it) } + groups).sortedByDescending { it.time }
}

@Composable
fun LogItemRow(
    item: LogItem,
    data: AppData,
    trailingFor: (@Composable (Entry) -> Unit)? = null,
    onDeleteMeal: ((MealLog) -> Unit)? = null,
) {
    when (item) {
        is LogItem.Single -> EntryRow(item.entry, data.productsById[item.entry.productId], if (trailingFor != null) { { trailingFor(item.entry) } } else null)
        is LogItem.MealGroup -> MealGroupRow(item, data, trailingFor, onDeleteMeal)
    }
}

@Composable
private fun MealGroupRow(g: LogItem.MealGroup, data: AppData, trailingFor: (@Composable (Entry) -> Unit)?, onDeleteMeal: ((MealLog) -> Unit)?) {
    var expanded by rememberSaveable(g.key) { mutableStateOf(false) }
    val total = g.entries.filter { EntryKind.countsAsEaten(it.kind) }
        .fold(Nutrients.ZERO) { acc, e -> data.productsById[e.productId]?.let { acc + it.forGrams(e.grams) } ?: acc }
    FcCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), padding = 10.dp) {
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.RestaurantMenu, null, tint = Fc.Accent, modifier = Modifier.size(32.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(g.log.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    Instant.ofEpochMilli(g.time).atZone(ZoneId.systemDefault()).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")) +
                        " · posiłek · ${g.entries.size} skł.",
                    style = MaterialTheme.typography.bodySmall, color = Fc.TextDim,
                )
            }
            Text("${total.kcal.fmt()} kcal", color = Fc.Accent, fontWeight = FontWeight.SemiBold)
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, if (expanded) "Zwiń" else "Szczegóły")
        }
        if (expanded) {
            Spacer(Modifier.padding(top = 6.dp))
            MacroPills(total.kcal, total.protein, total.fat, total.carbs)
            g.entries.forEach { e -> EntryRow(e, data.productsById[e.productId], if (trailingFor != null) { { trailingFor(e) } } else null) }
            if (onDeleteMeal != null) TextButton(onClick = { onDeleteMeal(g.log) }) { Text("Usuń cały posiłek", color = Fc.Danger) }
        }
    }
}
