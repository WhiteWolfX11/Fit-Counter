package com.fitcounter.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.fitcounter.data.Product
import com.fitcounter.logic.PackageUsage
import com.fitcounter.logic.fmt
import com.fitcounter.ui.theme.Fc
import java.io.File
import kotlin.math.max
import kotlin.math.min

@Composable
fun FcCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Fc.Surface2, Fc.Surface)))
            .border(1.dp, Fc.Outline.copy(alpha = 0.6f), shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(padding),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Fc.TextDim, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

/** Pierścień kalorii: ile zjedzono vs cel. */
@Composable
fun CalorieRing(eaten: Double, goal: Double, modifier: Modifier = Modifier, size: Dp = 150.dp) {
    val frac = if (goal > 0) (eaten / goal).toFloat() else 0f
    val over = frac > 1f
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(Fc.Outline, -220f, 260f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(
                if (over) Fc.Danger else Fc.Accent, -220f, 260f * min(frac, 1f), false, Offset(inset, inset), arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val left = goal - eaten
            Text(
                if (left >= 0) left.fmt() else "+" + (-left).fmt(),
                fontSize = 34.sp, fontWeight = FontWeight.Bold,
                color = if (left >= 0) MaterialTheme.colorScheme.onBackground else Fc.Danger,
            )
            Text(if (left >= 0) "kcal zostało" else "kcal ponad cel", style = MaterialTheme.typography.bodySmall, color = Fc.TextDim)
        }
    }
}

/** Pasek makroskładnika z informacją, ile zostało. */
@Composable
fun MacroBar(label: String, eaten: Double, goal: Double, color: Color, modifier: Modifier = Modifier, isLimit: Boolean = false, unit: String = "g", compact: Boolean = false) {
    val frac = if (goal > 0) (eaten / goal).toFloat() else 0f
    Column(modifier) {
        if (compact) {
            Text(label, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            Text("${eaten.fmt(if (goal < 10) 1 else 0)} / ${goal.fmt(if (goal < 10) 1 else 0)} $unit", style = MaterialTheme.typography.bodySmall, color = Fc.TextDim, maxLines = 1)
        } else Row(verticalAlignment = Alignment.Bottom) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("${eaten.fmt()} / ${goal.fmt()} $unit", style = MaterialTheme.typography.bodySmall, color = Fc.TextDim)
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Fc.Outline)) {
            Box(
                Modifier.fillMaxWidth(min(frac, 1f)).height(8.dp).clip(CircleShape)
                    .background(if (frac > 1f && (isLimit || frac > 1.15f)) Fc.Danger else color)
            )
        }
        val left = goal - eaten
        Text(
            when {
                isLimit && left < 0 -> (if (compact) "ponad o " else "limit przekroczony o ") + "${(-left).fmt(1)} $unit"
                isLimit -> (if (compact) "zostało " else "do limitu: ") + "${left.fmt(1)} $unit"
                left > 0 -> (if (compact) "brakuje " else "dobij jeszcze ") + "${left.fmt()} $unit"
                else -> "cel osiągnięty ✓"
            },
            maxLines = 1,
            style = MaterialTheme.typography.labelSmall,
            color = if (isLimit && left < 0) Fc.Danger else if (!isLimit && left <= 0) color else Fc.TextDim,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
fun ProductThumb(product: Product?, size: Dp = 52.dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size / 3.5f)
    Box(
        modifier.size(size).clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF2B3346), Color(0xFF1A1E2A)))),
        contentAlignment = Alignment.Center,
    ) {
        val path = product?.imagePath
        if (path != null && File(path).exists()) {
            AsyncImage(model = File(path), contentDescription = product?.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(size / 14))
        } else {
            Text(
                (product?.name ?: "?").take(2).uppercase(),
                color = Fc.Accent, fontWeight = FontWeight.Bold, fontSize = (size.value / 2.8f).sp,
            )
        }
    }
}

/** Pasek zużycia paczki: zjedzone (limonka) + oddane (róż). */
@Composable
fun PackageBar(usage: PackageUsage, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(Fc.Outline, cornerRadius = r)
        val e = usage.eatenFraction.toFloat().coerceIn(0f, 1f)
        val g = usage.givenFraction.toFloat().coerceIn(0f, 1f - e)
        if (e + g > 0f) drawRoundRect(Fc.Given, size = Size(size.width * (e + g), size.height), cornerRadius = r)
        if (e > 0f) drawRoundRect(Fc.Accent, size = Size(size.width * e, size.height), cornerRadius = r)
    }
}

/** Pole liczbowe (akceptuje przecinek). */
@Composable
fun NumberField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, suffix: String? = null, highlight: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = { s -> onChange(s.filter { it.isDigit() || it == ',' || it == '.' }) },
        label = { Text(label) },
        singleLine = true,
        suffix = if (suffix != null) { { Text(suffix) } } else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
        isError = highlight,
    )
}

/** Przełącznik jednostek g / %. */
@Composable
fun UnitToggle(percent: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier) {
        SegmentedButton(selected = !percent, onClick = { onChange(false) }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("gramy") }
        SegmentedButton(selected = percent, onClick = { onChange(true) }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("% paczki") }
    }
}

@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null, color: Color = MaterialTheme.colorScheme.onBackground) {
    FcCard(modifier, padding = 14.dp) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Fc.TextDim)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = color, fontWeight = FontWeight.Bold)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Fc.TextDim)
    }
}

/** Wykres słupkowy z linią celu. */
@Composable
fun BarChart(values: List<Double>, labels: List<String>, goal: Double, modifier: Modifier = Modifier, color: Color = Fc.Accent, highlightLast: Boolean = true) {
    val maxV = max(values.maxOrNull() ?: 0.0, goal) * 1.15
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(130.dp)) {
            if (maxV <= 0) return@Canvas
            val n = values.size
            val slot = size.width / n
            val bw = slot * 0.56f
            values.forEachIndexed { i, v ->
                val h = (v / maxV * size.height).toFloat()
                val x = i * slot + (slot - bw) / 2
                val c = when {
                    goal > 0 && v > goal * 1.1 -> Fc.Danger
                    highlightLast && i == n - 1 -> color
                    else -> color.copy(alpha = 0.55f)
                }
                drawRoundRect(Fc.Outline.copy(alpha = 0.5f), Offset(x, 0f), Size(bw, size.height), CornerRadius(bw / 3, bw / 3))
                if (h > 0) drawRoundRect(c, Offset(x, size.height - h), Size(bw, h), CornerRadius(bw / 3, bw / 3))
            }
            if (goal > 0) {
                val y = (size.height - goal / maxV * size.height).toFloat()
                var x = 0f
                while (x < size.width) {
                    drawLine(Color.White.copy(alpha = 0.45f), Offset(x, y), Offset(min(x + 8f, size.width), y), strokeWidth = 2f)
                    x += 14f
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            labels.forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = Fc.TextDim, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
    }
}

/** Wykres liniowy (np. 30 dni). */
@Composable
fun LineChart(values: List<Double>, goal: Double, modifier: Modifier = Modifier, color: Color = Fc.Accent) {
    val maxV = max(values.maxOrNull() ?: 0.0, goal) * 1.15
    Canvas(modifier.fillMaxWidth().height(110.dp)) {
        if (maxV <= 0 || values.size < 2) return@Canvas
        val step = size.width / (values.size - 1)
        fun y(v: Double) = (size.height - v / maxV * size.height).toFloat()
        if (goal > 0) drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, y(goal)), Offset(size.width, y(goal)), strokeWidth = 2f)
        val path = Path()
        val fill = Path()
        values.forEachIndexed { i, v ->
            val p = Offset(i * step, y(v))
            if (i == 0) { path.moveTo(p.x, p.y); fill.moveTo(p.x, size.height); fill.lineTo(p.x, p.y) } else { path.lineTo(p.x, p.y); fill.lineTo(p.x, p.y) }
        }
        fill.lineTo(size.width, size.height); fill.close()
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent)))
        drawPath(path, color, style = Stroke(4f, cap = StrokeCap.Round))
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(CircleShape).background(color.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 3.dp)) {
        Text(text, color = color, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun MacroPills(kcal: Double, p: Double, f: Double, c: Double, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill("${kcal.fmt()} kcal", Fc.Accent)
        Pill("B ${p.fmt(1)}", Fc.Protein)
        Pill("T ${f.fmt(1)}", Fc.Fat)
        Pill("W ${c.fmt(1)}", Fc.Carbs)
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

@Composable
fun HSpace(w: Dp) = Spacer(Modifier.width(w))

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))
