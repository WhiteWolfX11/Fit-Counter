package com.fitcounter.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.fitcounter.ui.theme.Fc
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

fun Long.asDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate()
fun Long.dateLabel(): String = asDate().format(DateTimeFormatter.ofPattern("d.MM.yyyy"))

/** Ile dni do końca terminu (ujemne = po terminie). */
fun daysLeft(expiresAt: Long): Long = ChronoUnit.DAYS.between(LocalDate.now(), expiresAt.asDate())

fun expiryColor(expiresAt: Long?): Color = when {
    expiresAt == null -> Fc.TextDim
    daysLeft(expiresAt) < 0 -> Fc.Danger
    daysLeft(expiresAt) <= 2 -> Fc.Fat
    else -> Fc.TextDim
}

fun expiryText(expiresAt: Long?): String? {
    if (expiresAt == null) return null
    val d = daysLeft(expiresAt)
    return when {
        d < 0 -> "po terminie (${expiresAt.dateLabel()})"
        d == 0L -> "termin: dziś"
        d == 1L -> "termin: jutro"
        else -> "ważne do ${expiresAt.dateLabel()} ($d dni)"
    }
}

/** Pole daty z kalendarzem. value = epoch millis lub null. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, value: Long?, onChange: (Long?) -> Unit, modifier: Modifier = Modifier, clearable: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Fc.TextDim)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { open = true }) {
                Icon(Icons.Outlined.CalendarMonth, null)
                Text("  " + (value?.dateLabel() ?: "wybierz"))
            }
            if (clearable && value != null) IconButton(onClick = { onChange(null) }) { Icon(Icons.Outlined.Close, "Wyczyść") }
        }
    }
    if (open) {
        // DatePicker operuje na północy UTC – przeliczamy na lokalny dzień
        val initial = (value ?: System.currentTimeMillis()).asDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    open = false
                    state.selectedDateMillis?.let { utc ->
                        val day = Instant.ofEpochMilli(utc).atZone(ZoneOffset.UTC).toLocalDate()
                        onChange(day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
                    }
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Anuluj") } },
        ) { DatePicker(state) }
    }
}
