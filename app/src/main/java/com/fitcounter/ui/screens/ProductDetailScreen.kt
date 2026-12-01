package com.fitcounter.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.fitcounter.data.FoodPackage
import com.fitcounter.data.Product
import com.fitcounter.data.ProductKind
import com.fitcounter.ui.components.DateField
import com.fitcounter.ui.components.dateLabel
import com.fitcounter.ui.components.expiryColor
import com.fitcounter.ui.components.expiryText
import com.fitcounter.logic.PackageUsage
import com.fitcounter.logic.fmt
import com.fitcounter.logic.forGrams
import com.fitcounter.logic.toAmount
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.Routes
import com.fitcounter.ui.components.AmountDialog
import com.fitcounter.ui.components.FcCard
import com.fitcounter.ui.components.RatingCard
import com.fitcounter.logic.ProductScore
import com.fitcounter.ui.components.NumberField
import com.fitcounter.ui.components.PackageBar
import com.fitcounter.ui.components.SectionTitle
import com.fitcounter.ui.components.UnitToggle
import com.fitcounter.ui.theme.Fc
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ProductDetailScreen(vm: AppViewModel, nav: NavController, productId: Long) {
    val data by vm.data.collectAsStateWithLifecycle()
    val product = data.productsById[productId]
    if (product == null) {
        if (data.loaded) LaunchedEffect(Unit) { nav.popBackStack() }
        return
    }
    val pkg = data.openPackages.filter { it.productId == productId }.minByOrNull { it.openedAt }
    val instances = data.instancesOf(productId)
    var addInstance by remember { mutableStateOf(false) }
    var editInstance by remember { mutableStateOf<FoodPackage?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var openDialog by remember { mutableStateOf(false) }
    var eatNoPackage by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Wstecz") }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { nav.navigate(Routes.editProduct(product.id)) }) { Icon(Icons.Outlined.Edit, "Edytuj") }
            IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Outlined.Delete, "Usuń") }
        }
        HeroImage(product)
        Spacer(Modifier.height(12.dp))
        Text(product.name, style = MaterialTheme.typography.headlineMedium)
        Text(
            listOfNotNull(
                product.brand.takeIf { it.isNotBlank() },
                when (product.kind) {
                    ProductKind.BY_WEIGHT -> "na wagę"
                    ProductKind.PIECES -> "paczka ${product.packageWeight.fmt()} g · ${product.pieces} szt. po ${product.pieceWeight.fmt(1)} g"
                    ProductKind.READY_MEAL -> "gotowy posiłek · wartości na porcję"
                    else -> "paczka ${product.packageWeight.fmt()} g"
                },
                product.barcode?.let { "kod $it" },
            ).joinToString(" · "),
            color = Fc.TextDim,
        )

        if (pkg != null) {
            PackageSection(vm, product, data.usage(pkg))
        } else {
            Spacer(Modifier.height(16.dp))
            val stock = instances.firstOrNull { !it.isOpened }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!product.isReadyMeal) Button(
                    onClick = {
                        when {
                            stock != null -> vm.openInstance(stock.id)
                            product.kind == ProductKind.BY_WEIGHT -> addInstance = true
                            else -> openDialog = true
                        }
                    },
                    modifier = Modifier.weight(1f).height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent),
                ) { Icon(Icons.Outlined.Inventory2, null); Spacer(Modifier.width(6.dp)); Text(if (stock != null) "Otwórz" else "Rozpocznij", maxLines = 1) }
                FilledTonalButton(onClick = { eatNoPackage = true }, modifier = Modifier.weight(1f).height(50.dp)) {
                    Icon(Icons.Outlined.Restaurant, null); Spacer(Modifier.width(6.dp)); Text("Zjadłem")
                }
            }
        }

        if (!product.isReadyMeal) {
            SectionTitle("Mam w domu: ${instances.size}") {
                TextButton(onClick = { addInstance = true }) { Text("+ Dodaj zakup") }
            }
            if (instances.isEmpty()) Text("Brak sztuk w zapasie. Dodaj zakup, żeby śledzić daty ważności.", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
            instances.forEach { inst ->
                val u = data.usage(inst)
                FcCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), padding = 12.dp, onClick = { editInstance = inst }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                (if (inst.isOpened) "Otwarta · zostało ${u.remaining.fmt()} g" else "W zapasie · ${inst.weight.fmt()} g"),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            val dates = listOfNotNull(
                                inst.purchasedAt?.let { "kupiono ${it.dateLabel()}" },
                                if (inst.isOpened) "otwarto ${inst.openedAt.dateLabel()}" else null,
                            ).joinToString(" · ")
                            if (dates.isNotEmpty()) Text(dates, color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
                            expiryText(inst.expiresAt)?.let { Text(it, color = expiryColor(inst.expiresAt), style = MaterialTheme.typography.bodySmall) }
                        }
                        if (!inst.isOpened) TextButton(onClick = { vm.openInstance(inst.id) }) { Text("Otwórz") }
                    }
                }
            }
        }

        SectionTitle(if (product.isReadyMeal) "Wartości odżywcze na porcję" else "Wartości odżywcze w 100 g")
        FcCard(Modifier.fillMaxWidth()) {
            NutrRow("Energia", "${product.kcal.fmt()} kcal", Fc.Accent)
            NutrRow("Białko", "${product.protein.fmt(1)} g", Fc.Protein)
            NutrRow("Tłuszcz", "${product.fat.fmt(1)} g", Fc.Fat)
            NutrRow("  w tym nasycone", "${product.saturatedFat.fmt(1)} g", Fc.TextDim)
            NutrRow("Węglowodany", "${product.carbs.fmt(1)} g", Fc.Carbs)
            NutrRow("  w tym cukry", "${product.sugars.fmt(1)} g", Fc.TextDim)
            NutrRow("Błonnik", "${product.fiber.fmt(1)} g", Fc.Fiber)
            NutrRow("Sól", "${product.salt.fmt(2)} g", Fc.Given)
            if (product.kind == ProductKind.PACKAGE || product.kind == ProductKind.PIECES) {
                val whole = product.forGrams(product.packageWeight)
                Spacer(Modifier.height(6.dp))
                Text("Cała paczka: ${whole.kcal.fmt()} kcal · B ${whole.protein.fmt()} g", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
            }
            if (product.kind == ProductKind.PIECES) {
                val one = product.forGrams(product.pieceWeight)
                Text("1 sztuka: ${one.kcal.fmt()} kcal · B ${one.protein.fmt(1)} g", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
            }
        }

        if (!product.isReadyMeal) {
            SectionTitle("Ocena produktu")
            RatingCard(remember(product) { ProductScore.rate(product, product.ingredients) })
            product.ingredients?.let {
                Text("Skład: $it", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
            } ?: TextButton(onClick = { nav.navigate(Routes.editProduct(product.id)) }) { Text("Dodaj zdjęcie składu, by ocena była dokładniejsza") }
        }

        val closed = data.packages.filter { it.productId == productId && !it.isOpen }
        if (closed.isNotEmpty()) {
            SectionTitle("Zakończone paczki: ${closed.size}")
            closed.take(5).forEach { p ->
                val u = data.usage(p)
                Text(
                    "${dateStr(p.openedAt)} – ${dateStr(p.closedAt ?: 0L)} · zjedzone ${u.eaten.fmt()} g · oddane ${(u.given + u.wasted).fmt()} g",
                    color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.height(32.dp))
    }

    if (addInstance || editInstance != null) {
        InstanceDialog(
            product = product, existing = editInstance,
            onDismiss = { addInstance = false; editInstance = null },
            onDelete = { id -> vm.deleteInstance(id); editInstance = null },
        ) { weight, count, bought, expires, opened ->
            val e = editInstance
            if (e != null) vm.updateInstance(e.copy(weight = weight, purchasedAt = bought, expiresAt = expires))
            else vm.addInstance(productId, weight, bought, expires, opened, count)
            addInstance = false; editInstance = null
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Usunąć produkt?") },
            text = { Text("Usunie to też jego paczki i wszystkie wpisy w historii.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; vm.deleteProduct(productId); nav.popBackStack() }) { Text("Usuń", color = Fc.Danger) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Anuluj") } },
        )
    }
    if (openDialog) {
        var w by remember { mutableStateOf(product.packageWeight.fmt()) }
        AlertDialog(
            onDismissRequest = { openDialog = false },
            title = { Text("Rozpocznij paczkę") },
            text = { NumberField(w, { w = it }, "Waga paczki", suffix = "g") },
            confirmButton = {
                TextButton(onClick = { openDialog = false; w.toAmount()?.let { vm.openPackage(productId, it) } }) { Text("Rozpocznij") }
            },
            dismissButton = { TextButton(onClick = { openDialog = false }) { Text("Anuluj") } },
        )
    }
    if (eatNoPackage) {
        AmountDialog(product, null, "Zjedzone", "Dodaj", onDismiss = { eatNoPackage = false }) { grams, openNew ->
            eatNoPackage = false
            vm.launch { vm.logFood(productId, grams, openNew) }
        }
    }
}

@Composable
private fun HeroImage(product: Product) {
    Box(
        Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(26.dp))
            .background(Brush.radialGradient(listOf(Color(0xFF34405A), Color(0xFF151923)))),
        contentAlignment = Alignment.Center,
    ) {
        val path = product.imagePath
        if (path != null && File(path).exists()) {
            AsyncImage(File(path), product.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(18.dp))
        } else {
            Text(product.name.take(2).uppercase(), fontSize = 56.sp, color = Fc.Accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun NutrRow(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, Modifier.weight(1f), color = if (label.startsWith("  ")) Fc.TextDim else MaterialTheme.colorScheme.onBackground)
        Text(value, color = color, fontWeight = FontWeight.SemiBold)
    }
}

fun dateStr(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    .format(java.time.format.DateTimeFormatter.ofPattern("d.MM"))

/** Sterowanie otwartą paczką: suwak g/%, porcja, poczęstunek, zamknięcie. */
@Composable
private fun PackageSection(vm: AppViewModel, product: Product, u: PackageUsage) {
    val pkg: FoodPackage = u.pkg
    var sliderValue by remember(u.used, pkg.weight) { mutableFloatStateOf(u.used.coerceIn(0.0, pkg.weight).toFloat()) }
    var pendingDecrease by remember { mutableStateOf<Float?>(null) }
    var eatDialog by remember { mutableStateOf(false) }
    var giveDialog by remember { mutableStateOf(false) }
    var closeDialog by remember { mutableStateOf(false) }
    var manualDialog by remember { mutableStateOf(false) }

    SectionTitle("Rozpoczęta paczka · od ${dateStr(pkg.openedAt)}")
    FcCard(Modifier.fillMaxWidth()) {
        val pct = if (pkg.weight > 0) sliderValue / pkg.weight.toFloat() * 100f else 0f
        Row(verticalAlignment = Alignment.Bottom) {
            Text("${pct.roundToInt()}%", fontSize = 40.sp, fontWeight = FontWeight.Bold, color = Fc.Accent)
            Spacer(Modifier.width(10.dp))
            Text("${sliderValue.roundToInt()} g z ${pkg.weight.fmt()} g zużyte", color = Fc.TextDim, modifier = Modifier.padding(bottom = 8.dp))
        }
        Slider(
            value = sliderValue,
            onValueChange = { sliderValue = (it / 5f).roundToInt() * 5f },
            onValueChangeFinished = {
                val v = sliderValue.toDouble()
                when {
                    v < u.used - 0.5 -> pendingDecrease = sliderValue
                    v > u.used + 0.5 -> vm.setPackageUsed(pkg.id, v)
                }
            },
            valueRange = 0f..pkg.weight.toFloat().coerceAtLeast(1f),
            colors = SliderDefaults.colors(thumbColor = Fc.Accent, activeTrackColor = Fc.Accent, inactiveTrackColor = Fc.Outline),
        )
        PackageBar(u, height = 6.dp)
        Spacer(Modifier.height(8.dp))
        Row {
            Legend("Ja", "${u.eaten.fmt()} g", Fc.Accent, Modifier.weight(1f))
            Legend("Poczęstunek", "${(u.given + u.wasted).fmt()} g", Fc.Given, Modifier.weight(1f))
            Legend("Zostało", "${u.remaining.fmt()} g", MaterialTheme.colorScheme.onBackground, Modifier.weight(1f))
        }
        val eatenN = product.forGrams(u.eaten)
        Text("Z tej paczki zjadłeś ${eatenN.kcal.fmt()} kcal", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
        TextButton(onClick = { manualDialog = true }) { Text("Ustaw dokładnie (g lub %)") }
    }
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { eatDialog = true }, modifier = Modifier.weight(1f).height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent)) {
            Icon(Icons.Outlined.Restaurant, null); Spacer(Modifier.width(6.dp)); Text("Zjadłem porcję")
        }
        FilledTonalButton(onClick = { giveDialog = true }, modifier = Modifier.weight(1f).height(50.dp)) {
            Icon(Icons.Outlined.VolunteerActivism, null); Spacer(Modifier.width(6.dp)); Text("Poczęstowałem")
        }
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick = { closeDialog = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Zakończ paczkę") }

    pendingDecrease?.let { newV ->
        AlertDialog(
            onDismissRequest = { pendingDecrease = null; sliderValue = u.used.toFloat() },
            icon = { Icon(Icons.Outlined.WarningAmber, null, tint = Fc.Fat) },
            title = { Text("Mniej niż wcześniej") },
            text = {
                Text(
                    "Ustawiasz ${(newV / pkg.weight * 100).roundToInt()}% (${newV.roundToInt()} g), a wcześniej było ${(u.fraction * 100).roundToInt()}% (${u.used.fmt()} g).\n\n" +
                        "To zmniejszy ostatnie wpisy z tej paczki o ${(u.used - newV).fmt()} g. Czy to korekta pomyłki?"
                )
            },
            confirmButton = { TextButton(onClick = { pendingDecrease = null; vm.setPackageUsed(pkg.id, newV.toDouble()) }) { Text("Tak, popraw") } },
            dismissButton = { TextButton(onClick = { pendingDecrease = null; sliderValue = u.used.toFloat() }) { Text("Anuluj") } },
        )
    }
    if (eatDialog) {
        AmountDialog(product, u, "Zjedzone", "Dodaj", onDismiss = { eatDialog = false }) { g, _ -> eatDialog = false; vm.eatFromPackage(pkg.id, g) }
    }
    if (giveDialog) {
        AmountDialog(product, u, "Poczęstunek", "Odlicz", showOpenSwitch = false, onDismiss = { giveDialog = false }) { g, _ -> giveDialog = false; vm.giveFromPackage(pkg.id, g) }
    }
    if (manualDialog) {
        var percent by remember { mutableStateOf(true) }
        var text by remember { mutableStateOf((u.fraction * 100).fmt(1)) }
        AlertDialog(
            onDismissRequest = { manualDialog = false },
            title = { Text("Ile paczki jest zużyte?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    UnitToggle(percent, { p ->
                        val cur = text.toAmount()
                        if (cur != null) text = if (p) (cur / pkg.weight * 100).fmt(1) else (cur / 100 * pkg.weight).fmt()
                        percent = p
                    })
                    NumberField(text, { text = it }, "Łącznie zużyte", suffix = if (percent) "%" else "g")
                    Text("Teraz: ${(u.fraction * 100).fmt(1)}% · ${u.used.fmt()} g", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    manualDialog = false
                    val v = text.toAmount() ?: return@TextButton
                    val grams = (if (percent) v / 100 * pkg.weight else v).coerceIn(0.0, pkg.weight)
                    if (grams < u.used - 0.5) pendingDecrease = grams.toFloat()
                    else vm.setPackageUsed(pkg.id, grams)
                }) { Text("Ustaw") }
            },
            dismissButton = { TextButton(onClick = { manualDialog = false }) { Text("Anuluj") } },
        )
    }
    if (closeDialog) {
        val rest = u.remaining
        val restKcal = product.forGrams(rest).kcal
        AlertDialog(
            onDismissRequest = { closeDialog = false },
            title = { Text("Zakończyć paczkę?") },
            text = {
                Text(
                    if (rest > 0.5) "W liczniku brakuje jeszcze ${rest.fmt()} g (${restKcal.fmt()} kcal). Zamknięcie paczki doliczy je do dzisiejszego bilansu – to koryguje wcześniejsze niedoszacowania."
                    else "Cała paczka jest już rozliczona."
                )
            },
            confirmButton = { TextButton(onClick = { closeDialog = false; vm.closePackage(pkg.id, remainderEaten = true) }) { Text(if (rest > 0.5) "Zamknij i dolicz" else "Zamknij") } },
            dismissButton = {
                Column(horizontalAlignment = Alignment.End) {
                    if (rest > 0.5) TextButton(onClick = { closeDialog = false; vm.closePackage(pkg.id, remainderEaten = false) }) { Text("Resztę oddałem / wyrzuciłem") }
                    TextButton(onClick = { closeDialog = false }) { Text("Anuluj") }
                }
            },
        )
    }
}

@Composable
private fun Legend(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Fc.TextDim)
        Text(value, color = color, fontWeight = FontWeight.SemiBold)
    }
}

/** Dodanie lub edycja kupionej sztuki: waga, liczba sztuk, data zakupu i ważności. */
@Composable
private fun InstanceDialog(
    product: Product,
    existing: FoodPackage?,
    onDismiss: () -> Unit,
    onDelete: (Long) -> Unit,
    onSave: (weight: Double, count: Int, bought: Long?, expires: Long?, opened: Boolean) -> Unit,
) {
    val byWeight = product.kind == ProductKind.BY_WEIGHT
    var weight by remember { mutableStateOf((existing?.weight ?: product.packageWeight).takeIf { it > 0 }?.fmt() ?: "") }
    var count by remember { mutableStateOf("1") }
    var bought by remember { mutableStateOf(existing?.purchasedAt ?: System.currentTimeMillis()) }
    var expires by remember { mutableStateOf(existing?.expiresAt) }
    var opened by remember { mutableStateOf(byWeight) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Dodaj zakup" else "Edytuj sztukę") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField(weight, { weight = it }, if (byWeight) "Waga kawałka" else "Waga", Modifier.weight(1f), suffix = "g", highlight = byWeight && weight.isBlank())
                    if (existing == null && !byWeight) NumberField(count, { count = it.filter(Char::isDigit) }, "Ile sztuk", Modifier.weight(0.8f))
                }
                DateField("Data zakupu", bought, { bought = it ?: System.currentTimeMillis() }, clearable = false)
                DateField("Data ważności", expires, { expires = it })
                if (existing == null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Od razu otwarta", Modifier.weight(1f))
                    androidx.compose.material3.Switch(opened, { opened = it })
                }
                if (existing != null) TextButton(onClick = { onDelete(existing.id) }) { Text("Usuń tę sztukę", color = Fc.Danger) }
            }
        },
        confirmButton = {
            TextButton(enabled = (weight.toAmount() ?: 0.0) > 0, onClick = {
                onSave(weight.toAmount() ?: 0.0, count.toIntOrNull() ?: 1, bought, expires, opened)
            }) { Text("Zapisz") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Anuluj") } },
    )
}
