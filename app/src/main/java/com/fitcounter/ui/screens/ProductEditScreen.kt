package com.fitcounter.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.fitcounter.ai.BarcodeScanner
import com.fitcounter.ai.ImageUtils
import com.fitcounter.ai.LabelOcr
import com.fitcounter.ai.ProductImageProcessor
import com.fitcounter.data.Product
import com.fitcounter.data.ProductKind
import androidx.compose.material3.FilterChip
import com.fitcounter.logic.LabelParser
import com.fitcounter.logic.ProductScore
import com.fitcounter.ui.components.RatingCard
import com.fitcounter.logic.fmt
import com.fitcounter.logic.toAmount
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.Routes
import com.fitcounter.ui.components.FcCard
import com.fitcounter.ui.components.NumberField
import com.fitcounter.ui.theme.Fc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class F(val label: String, val suffix: String) {
    KCAL("Energia", "kcal"), PROTEIN("Białko", "g"), FAT("Tłuszcz", "g"), SAT("w tym nasycone", "g"),
    CARBS("Węglowodany", "g"), SUGARS("w tym cukry", "g"), FIBER("Błonnik", "g"), SALT("Sól", "g"),
}

/** Kreator nowego produktu (kod → etykieta → zdjęcie) i edycja istniejącego. */
@Composable
fun ProductEditScreen(vm: AppViewModel, nav: NavController, productId: Long, initialBarcode: String) {
    val data by vm.data.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isNew = productId == 0L

    var loadedFrom by remember { mutableStateOf<Product?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var brand by rememberSaveable { mutableStateOf("") }
    var barcode by rememberSaveable { mutableStateOf(initialBarcode) }
    var weight by rememberSaveable { mutableStateOf("") }
    val values = remember { mutableStateMapOf<F, String>() }
    val aiFilled = remember { mutableStateMapOf<F, Boolean>() }
    var imagePath by rememberSaveable { mutableStateOf<String?>(null) }
    var openNow by rememberSaveable { mutableStateOf(true) }
    var kind by rememberSaveable { mutableStateOf(ProductKind.PACKAGE) }
    var pieces by rememberSaveable { mutableStateOf("") }
    var boughtWeight by rememberSaveable { mutableStateOf("") }
    var autoFlowStarted by rememberSaveable { mutableStateOf(false) }
    var ingredients by rememberSaveable { mutableStateOf("") }
    var ingBusy by remember { mutableStateOf(false) }
    var ingInfo by remember { mutableStateOf<String?>(null) }

    var ocrBusy by remember { mutableStateOf(false) }
    var ocrInfo by remember { mutableStateOf<String?>(null) }
    var ocrWarnings by remember { mutableStateOf<List<String>>(emptyList()) }
    var ocrRaw by remember { mutableStateOf<String?>(null) }
    var showRaw by remember { mutableStateOf(false) }
    var photoBusy by remember { mutableStateOf(false) }
    var photoInfo by remember { mutableStateOf<String?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var pendingCapture by rememberSaveable { mutableStateOf<String?>(null) }
    var captureTarget by rememberSaveable { mutableStateOf("") } // "label" | "photo"

    // Wczytanie istniejącego produktu do edycji
    LaunchedEffect(productId, data.loaded) {
        if (!isNew && loadedFrom == null) {
            val p = data.productsById[productId] ?: return@LaunchedEffect
            loadedFrom = p
            name = p.name; brand = p.brand; barcode = p.barcode.orEmpty(); weight = p.packageWeight.fmt()
            kind = p.kind; pieces = if (p.pieces > 0) p.pieces.toString() else ""
            imagePath = p.imagePath
            ingredients = p.ingredients.orEmpty()
            values[F.KCAL] = p.kcal.fmt(); values[F.PROTEIN] = p.protein.fmt(1); values[F.FAT] = p.fat.fmt(1)
            values[F.SAT] = p.saturatedFat.fmt(1); values[F.CARBS] = p.carbs.fmt(1); values[F.SUGARS] = p.sugars.fmt(1)
            values[F.FIBER] = p.fiber.fmt(1); values[F.SALT] = p.salt.fmt(2)
        }
    }

    // ---- Przetwarzanie zdjęć
    fun processLabel(uri: Uri, thenPhoto: () -> Unit) = scope.launch {
        ocrBusy = true; ocrInfo = null
        try {
            val bmp = withContext(Dispatchers.IO) { ImageUtils.load(context, uri, 2048) } ?: error("Nie można wczytać zdjęcia")
            val result = LabelOcr.recognize(bmp)
            val parsed = withContext(Dispatchers.Default) { LabelParser.parse(result.lines) }
            ocrRaw = result.rawText
            fun put(f: F, v: Double?, dec: Int = 1) { if (v != null) { values[f] = v.fmt(dec); aiFilled[f] = true } }
            put(F.KCAL, parsed.kcal, 0); put(F.PROTEIN, parsed.protein); put(F.FAT, parsed.fat); put(F.SAT, parsed.saturatedFat)
            put(F.CARBS, parsed.carbs); put(F.SUGARS, parsed.sugars); put(F.FIBER, parsed.fiber); put(F.SALT, parsed.salt, 2)
            if (parsed.packageWeight != null && weight.isBlank()) weight = parsed.packageWeight.fmt()
            ocrInfo = "Odczytano ${parsed.foundCount} z 8 wartości. Sprawdź i popraw, jeśli trzeba."
            ocrWarnings = parsed.warnings
            // Skład bywa na tym samym zdjęciu co tabela – wyciągnij go od razu
            val low = result.rawText.lowercase()
            if (ingredients.isBlank() && (low.contains("skład") || low.contains("sklad") || low.contains("ingredients") || low.contains("zutaten"))) {
                ingredients = ProductScore.extractIngredients(result.rawText)
                if (ingredients.isNotBlank()) ingInfo = "Skład odczytany z tego samego zdjęcia ✓"
            }
            thenPhoto()
        } catch (t: Throwable) {
            ocrInfo = "Nie udało się odczytać etykiety: ${t.message}"
        } finally { ocrBusy = false }
    }

    fun processIngredients(uri: Uri) = scope.launch {
        ingBusy = true; ingInfo = null
        try {
            val bmp = withContext(Dispatchers.IO) { ImageUtils.load(context, uri, 2048) } ?: error("Nie można wczytać zdjęcia")
            val result = LabelOcr.recognize(bmp)
            val text = ProductScore.extractIngredients(result.rawText)
            if (text.isBlank()) ingInfo = "Nie znaleziono tekstu składu – spróbuj ostrzejszego zdjęcia."
            else { ingredients = text; ingInfo = "Skład odczytany. Popraw literówki, jeśli są." }
        } catch (t: Throwable) {
            ingInfo = "Nie udało się odczytać składu: ${t.message}"
        } finally { ingBusy = false }
    }

    fun processPhoto(uri: Uri) = scope.launch {
        photoBusy = true; photoInfo = null
        try {
            val bmp = withContext(Dispatchers.IO) { ImageUtils.load(context, uri, 1280) } ?: error("Nie można wczytać zdjęcia")
            // Podpowiedź nazwy, marki i gramatury z frontu opakowania
            runCatching {
                val front = LabelOcr.recognize(bmp)
                val g = LabelParser.guessFront(front.lines)
                if (name.isBlank()) g.name?.let { name = it }
                if (brand.isBlank()) g.brand?.let { brand = it }
                if (weight.isBlank()) g.weight?.let { weight = it.fmt() }
            }
            val res = ProductImageProcessor.process(bmp)
            previewBitmap = res.bitmap
            val path = withContext(Dispatchers.IO) { ImageUtils.saveProductImage(context, res.bitmap) }
            imagePath = path
            photoInfo = res.message ?: "Tło usunięte, zdjęcie wyostrzone ✓"
        } catch (t: Throwable) {
            photoInfo = "Błąd przetwarzania zdjęcia: ${t.message}"
        } finally { photoBusy = false }
    }

    lateinit var launchCamera: (String) -> Unit
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = pendingCapture
        if (ok && path != null) {
            val uri = Uri.fromFile(File(path))
            when (captureTarget) {
                "label" -> processLabel(uri) { if (isNew && imagePath == null) launchCamera("photo") }
                "ingredients" -> processIngredients(uri)
                else -> processPhoto(uri)
            }
        }
    }
    launchCamera = { target ->
        val file = ImageUtils.newCaptureFile(context)
        pendingCapture = file.absolutePath
        captureTarget = target
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        try { takePicture.launch(uri) } catch (t: Throwable) { vm.toast("Brak aplikacji aparatu") }
    }
    var galleryTarget by rememberSaveable { mutableStateOf("") }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) when (galleryTarget) {
            "label" -> processLabel(uri) {}
            "ingredients" -> processIngredients(uri)
            else -> processPhoto(uri)
        }
    }
    fun pickFromGallery(target: String) { galleryTarget = target; pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    fun scanBarcode(continueFlow: Boolean) = scope.launch {
        try {
            val code = BarcodeScanner.scan(context)
            if (code != null) {
                val existing = vm.productByBarcode(code)
                if (existing != null && existing.id != productId) {
                    vm.toast("Ten produkt już jest w bazie: ${existing.name}")
                    nav.popBackStack(); nav.navigate(Routes.product(existing.id)); return@launch
                }
                barcode = code
            }
            if (continueFlow) launchCamera("label")
        } catch (t: Throwable) {
            vm.toast("Skaner niedostępny (${t.message}). Wpisz kod ręcznie.")
        }
    }

    // Automatyczny przebieg dla nowego produktu: kod → zdjęcie etykiety → zdjęcie paczki
    LaunchedEffect(Unit) {
        if (isNew && !autoFlowStarted) {
            autoFlowStarted = true
            if (initialBarcode.isBlank()) scanBarcode(continueFlow = true) else launchCamera("label")
        }
    }

    fun save() = scope.launch {
        val p = Product(
            id = productId,
            name = name.trim().ifBlank { "Produkt" },
            brand = brand.trim(),
            barcode = barcode.trim().ifBlank { null },
            kcal = values[F.KCAL]?.toAmount() ?: 0.0,
            protein = values[F.PROTEIN]?.toAmount() ?: 0.0,
            fat = values[F.FAT]?.toAmount() ?: 0.0,
            saturatedFat = values[F.SAT]?.toAmount() ?: 0.0,
            carbs = values[F.CARBS]?.toAmount() ?: 0.0,
            sugars = values[F.SUGARS]?.toAmount() ?: 0.0,
            fiber = values[F.FIBER]?.toAmount() ?: 0.0,
            salt = values[F.SALT]?.toAmount() ?: 0.0,
            packageWeight = if (kind == ProductKind.BY_WEIGHT) (weight.toAmount() ?: 0.0) else (weight.toAmount()?.takeIf { it > 0 } ?: 100.0),
            kind = kind,
            pieces = if (kind == ProductKind.PIECES) (pieces.toAmount()?.toInt() ?: 0) else 0,
            imagePath = imagePath,
            ingredients = ingredients.trim().ifBlank { null },
            createdAt = loadedFrom?.createdAt ?: System.currentTimeMillis(),
        )
        val id = vm.saveProduct(p)
        if (isNew && openNow) {
            if (kind == ProductKind.BY_WEIGHT) boughtWeight.toAmount()?.let { vm.addInstance(id, it, System.currentTimeMillis(), null, opened = true) }
            else vm.openPackage(id, p.packageWeight)
        }
        vm.toast(if (isNew) "Dodano ${p.name}" else "Zapisano zmiany")
        nav.popBackStack()
        if (isNew) nav.navigate(Routes.product(id))
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Wstecz") }
            Text(if (isNew) "Nowy produkt" else "Edycja produktu", style = MaterialTheme.typography.headlineMedium)
        }

        // 1. Kod kreskowy
        StepHeader(1, "Kod kreskowy", done = barcode.isNotBlank())
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(barcode, { barcode = it.filter(Char::isLetterOrDigit) }, label = { Text("Kod (unikalne ID)") }, singleLine = true, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = { scanBarcode(continueFlow = false) }, modifier = Modifier.height(56.dp)) { Icon(Icons.Outlined.QrCodeScanner, "Skanuj") }
        }

        // 2. Etykieta
        StepHeader(2, "Tył opakowania – wartości odżywcze", done = aiFilled.isNotEmpty())
        Text("Lokalny model OCR odczyta tabelę. Zrób zdjęcie prosto, w dobrym świetle.", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { launchCamera("label") }, enabled = !ocrBusy, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent)) {
                Icon(Icons.Outlined.CameraAlt, null); Spacer(Modifier.width(6.dp)); Text("Zdjęcie etykiety")
            }
            OutlinedButton(onClick = { pickFromGallery("label") }, enabled = !ocrBusy) { Icon(Icons.Outlined.PhotoLibrary, "Z galerii") }
        }
        if (ocrBusy) BusyRow("Model czyta etykietę…")
        ocrInfo?.let { Text(it, color = Fc.Accent, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
        ocrWarnings.forEach { Text("⚠ $it", color = Fc.Fat, style = MaterialTheme.typography.bodySmall) }
        ocrRaw?.let { raw ->
            TextButton(onClick = { showRaw = !showRaw }) { Text(if (showRaw) "Ukryj odczytany tekst" else "Pokaż odczytany tekst") }
            if (showRaw) Text(raw, color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
        }

        // 3. Zdjęcie produktu
        StepHeader(3, "Zdjęcie produktu", done = imagePath != null)
        Text("AI wytnie produkt z tła i lekko go upiększy (kontrast, kolory, cień).", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(22.dp))
                .background(Brush.radialGradient(listOf(Color(0xFF34405A), Color(0xFF151923)))),
            contentAlignment = Alignment.Center,
        ) {
            val bmp = previewBitmap
            when {
                photoBusy -> BusyRow("Usuwanie tła…")
                bmp != null -> Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(14.dp))
                imagePath != null -> AsyncImage(File(imagePath!!), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(14.dp))
                else -> Icon(Icons.Outlined.AutoAwesome, null, tint = Fc.TextDim, modifier = Modifier.size(40.dp))
            }
        }
        photoInfo?.let { Text(it, color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { launchCamera("photo") }, enabled = !photoBusy, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.CameraAlt, null); Spacer(Modifier.width(6.dp)); Text(if (imagePath == null) "Zrób zdjęcie" else "Zrób ponownie")
            }
            OutlinedButton(onClick = { pickFromGallery("photo") }, enabled = !photoBusy) { Icon(Icons.Outlined.PhotoLibrary, "Z galerii") }
        }

        // 4. Skład
        StepHeader(4, "Skład – ocena produktu", done = ingredients.isNotBlank())
        Text("Zrób zdjęcie listy składników. Ocena liczona lokalnie: Nutri-Score + dodatki, cukier, olej palmowy, stopień przetworzenia.", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { launchCamera("ingredients") }, enabled = !ingBusy, modifier = Modifier.weight(1f)) {
                Icon(Icons.Outlined.CameraAlt, null); Spacer(Modifier.width(6.dp)); Text("Zdjęcie składu")
            }
            OutlinedButton(onClick = { pickFromGallery("ingredients") }, enabled = !ingBusy) { Icon(Icons.Outlined.PhotoLibrary, "Z galerii") }
        }
        if (ingBusy) BusyRow("Model czyta skład…")
        ingInfo?.let { Text(it, color = Fc.Accent, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(ingredients, { ingredients = it }, label = { Text("Skład") }, minLines = 2, maxLines = 6, modifier = Modifier.fillMaxWidth())
        if (values[F.KCAL] != null) {
            val preview = Product(
                name = name, kcal = values[F.KCAL]?.toAmount() ?: 0.0, protein = values[F.PROTEIN]?.toAmount() ?: 0.0,
                fat = values[F.FAT]?.toAmount() ?: 0.0, saturatedFat = values[F.SAT]?.toAmount() ?: 0.0,
                carbs = values[F.CARBS]?.toAmount() ?: 0.0, sugars = values[F.SUGARS]?.toAmount() ?: 0.0,
                fiber = values[F.FIBER]?.toAmount() ?: 0.0, salt = values[F.SALT]?.toAmount() ?: 0.0,
            )
            Spacer(Modifier.height(8.dp))
            RatingCard(ProductScore.rate(preview, ingredients.ifBlank { null }), compact = true)
        }

        // 5. Dane
        StepHeader(5, "Sprawdź dane", done = name.isNotBlank() && values[F.KCAL] != null)
        OutlinedTextField(name, { name = it }, label = { Text("Nazwa") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(brand, { brand = it }, label = { Text("Marka") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        Text("Rodzaj", style = MaterialTheme.typography.labelSmall, color = Fc.TextDim)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(kind == ProductKind.PACKAGE, { kind = ProductKind.PACKAGE }, { Text("Paczka") })
            FilterChip(kind == ProductKind.PIECES, { kind = ProductKind.PIECES }, { Text("Na sztuki") })
            FilterChip(kind == ProductKind.BY_WEIGHT, { kind = ProductKind.BY_WEIGHT }, { Text("Na wagę") })
        }
        Text(
            when (kind) {
                ProductKind.PIECES -> "Np. chleb, ciastka – wpisujesz ile sztuk zjadłeś, a aplikacja liczy gramy."
                ProductKind.BY_WEIGHT -> "Np. szynka, ser z lady – bez stałej gramatury, wagę podajesz przy zakupie."
                else -> "Paczka o stałej gramaturze."
            },
            color = Fc.TextDim, style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (kind != ProductKind.BY_WEIGHT) NumberField(weight, { weight = it }, "Waga paczki", Modifier.weight(1f), suffix = "g")
            if (kind == ProductKind.PIECES) NumberField(pieces, { pieces = it.filter(Char::isDigit) }, "Sztuk w paczce", Modifier.weight(1f), suffix = "szt.")
        }
        if (kind == ProductKind.PIECES) {
            val pw = (weight.toAmount() ?: 0.0) / (pieces.toAmount()?.takeIf { it > 0 } ?: 1.0)
            if ((pieces.toAmount() ?: 0.0) > 0) Text("1 sztuka ≈ ${pw.fmt(1)} g", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(12.dp))
        FcCard(Modifier.fillMaxWidth()) {
            Text("Na 100 g", style = MaterialTheme.typography.labelSmall, color = Fc.TextDim)
            F.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    pair.forEach { f ->
                        NumberField(
                            values[f].orEmpty(), { values[f] = it; aiFilled.remove(f) },
                            label = if (aiFilled[f] == true) "${f.label} · AI" else f.label,
                            suffix = f.suffix, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (aiFilled.isNotEmpty()) Text("Pola oznaczone „AI” uzupełnił model – popraw, jeśli coś się nie zgadza.", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
        if (isNew) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Checkbox(openNow, { openNow = it })
                Text(if (kind == ProductKind.BY_WEIGHT) "Mam to w domu (otwarte)" else "Rozpocznij paczkę od razu")
            }
            if (openNow && kind == ProductKind.BY_WEIGHT) NumberField(boughtWeight, { boughtWeight = it }, "Waga kupionego kawałka", Modifier.fillMaxWidth(), suffix = "g")
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { save() }, enabled = name.isNotBlank() && !ocrBusy && !photoBusy,
            modifier = Modifier.fillMaxWidth().height(54.dp), colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent),
        ) { Text("Zapisz produkt", fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun StepHeader(n: Int, title: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 22.dp, bottom = 8.dp)) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(if (done) Fc.Accent else Fc.Surface2),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Outlined.CheckCircle, null, tint = Fc.Bg, modifier = Modifier.size(18.dp))
            else Text("$n", color = Fc.TextDim, style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun BusyRow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Fc.Accent)
        Spacer(Modifier.width(10.dp))
        Text(text, color = Fc.TextDim)
    }
}
