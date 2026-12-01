package com.fitcounter.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitcounter.ai.GeminiClient
import com.fitcounter.ai.LocalLlm
import com.fitcounter.logic.ChefMode
import com.fitcounter.logic.ChefPrompt
import com.fitcounter.logic.PantryItem
import com.fitcounter.ui.AppViewModel
import com.fitcounter.ui.components.FcCard
import com.fitcounter.ui.components.SectionTitle
import com.fitcounter.ui.components.daysLeft
import com.fitcounter.logic.asNutrients
import com.fitcounter.ui.theme.Fc
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Asystent kuchenny: co ugotować z tego, co mam / co dokupić. Domyślnie Gemini (online), opcjonalnie Gemma 3 1B offline. */
@Composable
fun ChefScreen(vm: AppViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by LocalLlm.state.collectAsStateWithLifecycle()
    val prefs = remember { context.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE) }

    var token by rememberSaveable { mutableStateOf(prefs.getString("hf_token", "").orEmpty()) }
    var mode by rememberSaveable { mutableStateOf(ChefMode.COOK) }
    var extra by rememberSaveable { mutableStateOf("") }
    var answer by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var allowMobile by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    var offline by rememberSaveable { mutableStateOf(prefs.getBoolean("chef_offline", false)) }
    val online = GeminiClient.isConfigured && !offline

    LaunchedEffect(Unit) { LocalLlm.refresh(context) }
    DisposableEffect(Unit) { onDispose { LocalLlm.release() } }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) LocalLlm.import(context, uri) }
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    val pantry = data.packages.filter { it.isOpen }.mapNotNull { pkg ->
        val p = data.productsById[pkg.productId] ?: return@mapNotNull null
        if (p.isReadyMeal) return@mapNotNull null
        val grams = if (pkg.isOpened) data.usage(pkg).remaining else pkg.weight
        if (grams < 5) null else PantryItem(p.name, grams, pkg.expiresAt?.let { daysLeft(it) }, pkg.isOpened, p.kcal)
    }
    val goal = data.goals.asNutrients()
    val eaten = data.totalsFor(LocalDate.now())

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Wstecz") }
            Text("Asystent kuchenny", style = MaterialTheme.typography.headlineMedium)
        }
        Text(
            if (online) "Gemini od Google – potrzebny internet. Wysyłana jest tylko lista produktów i kalorie."
            else "Lokalny model Gemma 3 1B – działa bez internetu, dane nie opuszczają telefonu.",
            color = Fc.TextDim, style = MaterialTheme.typography.bodySmall,
        )

        when (val s = if (online) LocalLlm.State.Ready else state) {
            is LocalLlm.State.Ready -> {
                SectionTitle("Czego potrzebujesz?")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(mode == ChefMode.COOK, { mode = ChefMode.COOK }, { Text("Co ugotować") })
                    FilterChip(mode == ChefMode.SHOP, { mode = ChefMode.SHOP }, { Text("Co dokupić") })
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (pantry.isEmpty()) "Nie masz nic w „Mam w domu” – model zaproponuje coś ogólnego."
                    else "Mam w domu: ${pantry.size} produktów (najpierw te z krótką datą).",
                    color = Fc.TextDim, style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(extra, { extra = it }, label = { Text("Dodatkowe życzenie (opcjonalnie)") },
                    placeholder = { Text("np. na ciepło, do 20 minut, bez mięsa") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        busy = true; answer = null
                        scope.launch {
                            answer = runCatching {
                                val kcalLeft = goal.kcal - eaten.kcal
                                val proteinLeft = goal.protein - eaten.protein
                                if (online) GeminiClient.generate(context, ChefPrompt.plain(mode, pantry, kcalLeft, proteinLeft, extra))
                                else LocalLlm.generate(context, ChefPrompt.build(mode, pantry, kcalLeft, proteinLeft, extra))
                            }.getOrElse { "Błąd: ${it.message}" }
                            busy = false
                        }
                    },
                    enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent),
                ) {
                    Icon(Icons.Outlined.AutoAwesome, null); Spacer(Modifier.width(8.dp))
                    Text(if (mode == ChefMode.COOK) "Zaproponuj posiłki" else "Zaproponuj zakupy", fontWeight = FontWeight.SemiBold)
                }
                if (busy) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 12.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Fc.Accent)
                    Spacer(Modifier.width(10.dp))
                    Text(if (online) "Model myśli…" else "Model myśli… (pierwsze pytanie trwa dłużej)", color = Fc.TextDim)
                }
                answer?.let {
                    Spacer(Modifier.height(12.dp))
                    FcCard(Modifier.fillMaxWidth()) { SelectionContainer { Text(it.replace("**", "")) } }
                    Text(if (online) "Kalorie są szacunkowe – dokładne policzy aplikacja, gdy zapiszesz posiłek." else "Model jest mały – traktuj kalorie jako przybliżenie, a przepis jako inspirację.", color = Fc.TextDim,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
                }
                Spacer(Modifier.height(24.dp))
                if (!online && state is LocalLlm.State.Ready) TextButton(onClick = { scope.launch { LocalLlm.delete(context) } }) { Text("Usuń model z telefonu (zwolni ~555 MB)", color = Fc.TextDim) }
            }

            is LocalLlm.State.Downloading -> {
                SectionTitle("Pobieranie modelu")
                FcCard(Modifier.fillMaxWidth()) {
                    val mb = s.done / 1_048_576
                    val totalMb = s.total / 1_048_576
                    if (s.total > 0) LinearProgressIndicator(progress = { (s.done.toFloat() / s.total).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = Fc.Accent)
                    else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Fc.Accent)
                    Spacer(Modifier.height(8.dp))
                    Text(if (totalMb > 0) "$mb / $totalMb MB" else "$mb MB", color = Fc.TextDim)
                    Text("Możesz wyjść z tego ekranu – pobieranie trwa dalej. Po przerwie wznowi się od miejsca, w którym stanęło.",
                        color = Fc.TextDim, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                    TextButton(onClick = { LocalLlm.cancelDownload(context) }) { Text("Wstrzymaj") }
                }
            }

            else -> {
                if (s is LocalLlm.State.Error) Text("⚠ ${s.message}", color = Fc.Danger, modifier = Modifier.padding(top = 12.dp))
                SectionTitle("Jednorazowa instalacja modelu (~555 MB)")
                FcCard(Modifier.fillMaxWidth()) {
                    Text("Asystent potrzebuje modelu AI, który raz pobierze się na telefon. Potem działa bez internetu.",
                        style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    val wifi = LocalLlm.isOnUnmeteredNetwork(context)
                    if (!wifi) {
                        Text("Nie jesteś na Wi-Fi. Model ma ~555 MB – lepiej poczekać na Wi-Fi.", color = Fc.Fat, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { allowMobile = !allowMobile }) { Text(if (allowMobile) "✓ Pobierz mimo to przez dane komórkowe" else "Pobierz mimo to przez dane komórkowe") }
                    }
                    Button(
                        onClick = { LocalLlm.download(context) },
                        enabled = wifi || allowMobile,
                        modifier = Modifier.fillMaxWidth().height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = Fc.Accent),
                    ) { Text("Pobierz model", fontWeight = FontWeight.SemiBold) }
                    Spacer(Modifier.height(6.dp))
                    Text("Gemma is provided under and subject to the Gemma Terms of Use.", color = Fc.TextDim, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { open(LocalLlm.TERMS_URL) }) { Text("Warunki użytkowania Gemma") }
                }
                Spacer(Modifier.height(10.dp))
                TextButton(onClick = { showAdvanced = !showAdvanced }) { Text(if (showAdvanced) "Ukryj opcje zaawansowane" else "Opcje zaawansowane") }
                if (showAdvanced) FcCard(Modifier.fillMaxWidth()) {
                    Text("Pobranie prosto z Hugging Face (wymaga akceptacji licencji i tokenu „Read”):", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        OutlinedButton(onClick = { open(LocalLlm.MODEL_PAGE) }) { Text("Model") }
                        OutlinedButton(onClick = { open(LocalLlm.TOKEN_PAGE) }) { Text("Tokeny") }
                    }
                    OutlinedTextField(token, { token = it.trim(); prefs.edit().putString("hf_token", token).apply() },
                        label = { Text("Token Hugging Face (hf_…)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { LocalLlm.download(context, token) }, enabled = token.isNotBlank()) { Text("Pobierz z Hugging Face") }
                }
                Spacer(Modifier.height(10.dp))
                FcCard(Modifier.fillMaxWidth()) {
                    Text("Masz już plik gemma3-1b-it-int4.task (np. pobrany w przeglądarce)?", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { importer.launch(arrayOf("*/*")) }) { Text("Importuj plik modelu") }
                }
            }
        }
        if (GeminiClient.isConfigured) {
            TextButton(onClick = { offline = !offline; prefs.edit().putBoolean("chef_offline", offline).apply(); answer = null }) {
                Text(if (offline) "Wróć do Gemini (online)" else "Tryb offline: Gemma 1B (słabszy)", color = Fc.TextDim)
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}
