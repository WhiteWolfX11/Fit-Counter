package com.fitcounter.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Lokalny model językowy Gemma 3 1B (int4, ~555 MB) uruchamiany przez MediaPipe LLM Inference.
 * Model jest pobierany raz (tylko przez Wi-Fi) albo importowany z pliku. Ładowany do pamięci dopiero
 * przy pierwszym pytaniu i zwalniany po wyjściu z ekranu – nie zużywa baterii w tle.
 */
object LocalLlm {
    const val FILE_NAME = "gemma3-1b-it-int4.task"
    /** Kopia modelu w wydaniu "model-gemma" naszego publicznego repo – bez konta i tokenu. */
    const val GITHUB_URL = "https://github.com/WhiteWolfX11/Fit-Counter/releases/download/model-gemma/$FILE_NAME"
    const val HF_URL = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/$FILE_NAME"
    const val TERMS_URL = "https://ai.google.dev/gemma/terms"
    const val MODEL_PAGE = "https://huggingface.co/litert-community/Gemma3-1B-IT"
    const val TOKEN_PAGE = "https://huggingface.co/settings/tokens"
    private const val MIN_VALID_BYTES = 100L * 1024 * 1024

    sealed interface State {
        data object Missing : State
        data class Downloading(val done: Long, val total: Long) : State
        data object Ready : State
        data class Error(val message: String) : State
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<State>(State.Missing)
    val state: StateFlow<State> = _state
    private var job: Job? = null
    private val lock = Mutex()
    private var engine: LlmInference? = null

    private fun dir(ctx: Context) = File(ctx.filesDir, "llm").apply { mkdirs() }
    fun modelFile(ctx: Context) = File(dir(ctx), FILE_NAME)
    private fun partFile(ctx: Context) = File(dir(ctx), "$FILE_NAME.part")

    fun refresh(ctx: Context) {
        if (_state.value is State.Downloading) return
        _state.value = if (modelFile(ctx).length() > MIN_VALID_BYTES) State.Ready else State.Missing
    }

    fun isOnUnmeteredNetwork(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /** Pobieranie z wznawianiem (Range). Token HF jest potrzebny, bo Gemma wymaga akceptacji licencji. */
    fun download(ctx: Context, token: String = "") {
        val url = if (token.isBlank()) GITHUB_URL else HF_URL
        if (job?.isActive == true) return
        val app = ctx.applicationContext
        _state.value = State.Downloading(partFile(app).length(), 0)
        job = scope.launch {
            try {
                val part = partFile(app)
                var current = url
                var conn: HttpURLConnection
                var redirects = 0
                while (true) {
                    conn = (URL(current).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 20_000; readTimeout = 60_000
                        // Token wysyłamy tylko do huggingface.co – nie do CDN, na który przekierowuje.
                        if (token.isNotBlank() && URL(current).host.endsWith("huggingface.co")) setRequestProperty("Authorization", "Bearer ${token.trim()}")
                        if (part.length() > 0) setRequestProperty("Range", "bytes=${part.length()}-")
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val loc = conn.getHeaderField("Location") ?: error("Przekierowanie bez adresu")
                        current = URL(URL(current), loc).toString(); conn.disconnect()
                        if (++redirects > 8) error("Za dużo przekierowań")
                        continue
                    }
                    when (code) {
                        404 -> error("Model nie jest jeszcze opublikowany na serwerze aplikacji. Spróbuj później albo użyj opcji zaawansowanych.")
                        401, 403 -> error("Brak dostępu ($code). Zaakceptuj licencję Gemma na Hugging Face i wklej token „Read”.")
                        416 -> { conn.disconnect(); part.renameTo(modelFile(app)); refresh(app); return@launch }
                        200, 206 -> {}
                        else -> error("Serwer zwrócił kod $code")
                    }
                    break
                }
                val append = conn.responseCode == 206
                if (!append) part.delete()
                val already = if (append) part.length() else 0L
                val total = already + conn.contentLengthLong.coerceAtLeast(0)
                conn.inputStream.use { input ->
                    FileOutputStream(part, append).use { out ->
                        val buf = ByteArray(256 * 1024)
                        var done = already
                        var lastEmit = 0L
                        while (true) {
                            ensureActive()
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); done += n
                            if (done - lastEmit > 2_000_000) { lastEmit = done; _state.value = State.Downloading(done, total) }
                        }
                    }
                }
                if (part.length() < MIN_VALID_BYTES) { part.delete(); error("Pobrany plik jest za mały – to nie jest model.") }
                modelFile(app).delete()
                part.renameTo(modelFile(app))
                _state.value = State.Ready
            } catch (t: kotlinx.coroutines.CancellationException) {
                _state.value = State.Missing; throw t
            } catch (t: Throwable) {
                _state.value = State.Error(t.message ?: t.toString())
            }
        }
    }

    fun cancelDownload(ctx: Context) { job?.cancel(); job = null; _state.value = State.Missing; refresh(ctx) }

    /** Import pliku .task pobranego ręcznie (np. przeglądarką). */
    fun import(ctx: Context, uri: Uri) {
        val app = ctx.applicationContext
        job = scope.launch {
            try {
                _state.value = State.Downloading(0, 0)
                val tmp = partFile(app); tmp.delete()
                val total = app.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
                app.contentResolver.openInputStream(uri)!!.use { input ->
                    FileOutputStream(tmp).use { out ->
                        val buf = ByteArray(256 * 1024); var done = 0L; var last = 0L
                        while (true) {
                            val n = input.read(buf); if (n < 0) break
                            out.write(buf, 0, n); done += n
                            if (done - last > 2_000_000) { last = done; _state.value = State.Downloading(done, total) }
                        }
                    }
                }
                if (tmp.length() < MIN_VALID_BYTES) { tmp.delete(); error("To nie wygląda na plik modelu (.task).") }
                modelFile(app).delete(); tmp.renameTo(modelFile(app))
                _state.value = State.Ready
            } catch (t: Throwable) { _state.value = State.Error(t.message ?: t.toString()) }
        }
    }

    suspend fun delete(ctx: Context) {
        release()
        withContext(Dispatchers.IO) { modelFile(ctx).delete(); partFile(ctx).delete() }
        refresh(ctx)
    }

    /** Generuje odpowiedź (blokująco na wątku IO). Pierwsze wywołanie ładuje model (kilka sekund). */
    suspend fun generate(ctx: Context, prompt: String): String = lock.withLock {
        withContext(Dispatchers.IO) {
            val llm = engine ?: LlmInference.createFromOptions(
                ctx.applicationContext,
                LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelFile(ctx).absolutePath)
                    .setMaxTokens(1280)
                    .build(),
            ).also { engine = it }
            llm.generateResponse(prompt).trim()
        }
    }

    /** Zwolnienie pamięci (~1 GB RAM) – wołane po wyjściu z ekranu asystenta. */
    fun release() {
        scope.launch { lock.withLock { runCatching { engine?.close() }; engine = null } }
    }
}
