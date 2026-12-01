package com.fitcounter.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitcounter.data.AppDatabase
import com.fitcounter.data.Entry
import com.fitcounter.data.EntryKind
import com.fitcounter.data.FoodPackage
import com.fitcounter.data.Goals
import com.fitcounter.data.Backup
import com.fitcounter.data.MealLog
import com.fitcounter.data.ProductKind
import com.fitcounter.data.WeightEntry
import com.fitcounter.data.Meal
import com.fitcounter.data.MealItem
import com.fitcounter.data.Product
import com.fitcounter.logic.Nutrients
import com.fitcounter.logic.PackageUsage
import com.fitcounter.logic.fmt
import com.fitcounter.logic.forGrams
import com.fitcounter.logic.startMillis
import com.fitcounter.logic.usageOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

data class AppData(
    val products: List<Product> = emptyList(),
    val packages: List<FoodPackage> = emptyList(),
    val entries: List<Entry> = emptyList(),
    val meals: List<Meal> = emptyList(),
    val mealItems: List<MealItem> = emptyList(),
    val goals: Goals = Goals(),
    val mealLogs: List<MealLog> = emptyList(),
    val weights: List<WeightEntry> = emptyList(),
    val loaded: Boolean = false,
) {
    val productsById: Map<Long, Product> by lazy { products.associateBy { it.id } }
    /** Otwarte (rozpoczęte) paczki. */
    val openPackages: List<FoodPackage> by lazy { packages.filter { it.isActiveOpened } }
    /** Nieotwarte sztuki w zapasie. */
    val stockPackages: List<FoodPackage> by lazy { packages.filter { it.isOpen && !it.isOpened } }
    val mealLogsById: Map<Long, MealLog> by lazy { mealLogs.associateBy { it.id } }
    val latestWeight: WeightEntry? get() = weights.lastOrNull()

    fun usage(pkg: FoodPackage): PackageUsage = usageOf(pkg, entries)
    /** Paczka, do której trafi jedzenie: otwarta albo (gdy brak) nieotwarta z najkrótszym terminem. */
    fun openPackageOf(productId: Long): FoodPackage? =
        packages.filter { it.productId == productId && it.isActiveOpened }.minByOrNull { it.openedAt }
            ?: packages.filter { it.productId == productId && it.isOpen }.minWithOrNull(compareBy({ it.expiresAt ?: Long.MAX_VALUE }, { it.openedAt }))

    fun instancesOf(productId: Long) = packages.filter { it.productId == productId && it.isOpen }
        .sortedWith(compareBy({ if (it.isOpened) 0 else 1 }, { it.expiresAt ?: Long.MAX_VALUE }))

    fun itemsOf(mealId: Long) = mealItems.filter { it.mealId == mealId }.sortedBy { it.position }

    fun totalsFor(date: LocalDate): Nutrients {
        val from = date.startMillis()
        val to = date.plusDays(1).startMillis()
        return entries.asSequence()
            .filter { it.timestamp in from until to && EntryKind.countsAsEaten(it.kind) }
            .fold(Nutrients.ZERO) { acc, e -> productsById[e.productId]?.let { acc + it.forGrams(e.grams) } ?: acc }
    }

    fun entriesFor(date: LocalDate): List<Entry> {
        val from = date.startMillis()
        val to = date.plusDays(1).startMillis()
        return entries.filter { it.timestamp in from until to }.sortedByDescending { it.timestamp }
    }

    /** Ostatnio używane produkty (do szybkiego wyboru). */
    val recentProductIds: List<Long> by lazy {
        entries.asReversed().asSequence().map { it.productId }.distinct().take(12).toList()
    }
}

/** Pytanie zadawane, gdy wpisana ilość przekracza zawartość paczki. */
data class OverflowQuestion(
    val product: Product,
    val usage: PackageUsage,
    val grams: Double,
    val answer: CompletableDeferred<OverflowAnswer> = CompletableDeferred(),
)

enum class OverflowAnswer { CLOSE_PACKAGE, NEXT_PACKAGE, CORRECT }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = AppDatabase.get(app).dao()

    val data: StateFlow<AppData> = combine(
        combine(dao.products(), dao.packages(), dao.entries()) { p, pk, e -> Triple(p, pk, e) },
        combine(dao.meals(), dao.mealItems(), dao.mealLogs()) { m, mi, ml -> Triple(m, mi, ml) },
        dao.goals(), dao.weights(),
    ) { (p, pk, e), (m, mi, ml), g, w ->
        AppData(p, pk, e, m, mi, g ?: Goals(), ml, w, loaded = true)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppData())

    private val _overflow = MutableStateFlow<OverflowQuestion?>(null)
    val overflow: StateFlow<OverflowQuestion?> = _overflow.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    fun toast(msg: String) { _messages.tryEmit(msg) }

    /** Uruchamia operację w zakresie ViewModelu (przetrwa zamknięcie ekranu). */
    fun launch(block: suspend () -> Unit) = viewModelScope.launch { block() }

    fun answerOverflow(a: OverflowAnswer) {
        _overflow.value?.answer?.complete(a)
        _overflow.value = null
    }

    private suspend fun ask(q: OverflowQuestion): OverflowAnswer {
        _overflow.value = q
        return q.answer.await()
    }

    // ---------------------------------------------------------------- Dziennik

    /**
     * Dodaje zjedzoną ilość. Jeśli produkt ma otwartą paczkę – liczy się do niej.
     * Gdy ilość przekracza zawartość paczki, pyta użytkownika co zrobić. Zwraca false, gdy użytkownik chce poprawić wpis.
     */
    suspend fun logFood(
        productId: Long, grams: Double, openNewIfNone: Boolean,
        kind: Int = EntryKind.EATEN, mealLogId: Long? = null,
    ): Boolean {
        if (grams <= 0) return false
        val product = dao.product(productId) ?: return false
        var pkg = if (product.isReadyMeal) null else dao.openPackageFor(productId)
        if (pkg == null) {
            if (!openNewIfNone || product.isReadyMeal || product.kind == ProductKind.BY_WEIGHT) {
                dao.insertEntry(Entry(productId = productId, packageId = null, grams = grams, kind = kind, mealLogId = mealLogId))
                return true
            }
            val id = dao.insertPackage(FoodPackage(productId = productId, weight = product.packageWeight, purchasedAt = System.currentTimeMillis()))
            pkg = dao.pkg(id)!!
        }
        return addToPackage(product, pkg, grams, kind, mealLogId)
    }

    private suspend fun ensureOpened(pkg: FoodPackage): FoodPackage {
        if (pkg.isOpened) return pkg
        val opened = pkg.copy(isOpened = true, openedAt = System.currentTimeMillis())
        dao.updatePackage(opened)
        return opened
    }

    private suspend fun addToPackage(product: Product, pkgIn: FoodPackage, grams: Double, kind: Int, mealLogId: Long? = null): Boolean {
        val pkg = ensureOpened(pkgIn)
        val usage = usageOf(pkg, dao.entriesOfPackage(pkg.id))
        if (grams <= usage.remaining + 0.5) {
            dao.insertEntry(Entry(productId = product.id, packageId = pkg.id, grams = grams, kind = kind, mealLogId = mealLogId))
            return true
        }
        when (ask(OverflowQuestion(product, usage, grams))) {
            OverflowAnswer.CLOSE_PACKAGE -> {
                dao.insertEntry(Entry(productId = product.id, packageId = pkg.id, grams = grams, kind = kind, mealLogId = mealLogId))
                dao.updatePackage(pkg.copy(closedAt = System.currentTimeMillis()))
                toast("Paczka „${product.name}” zamknięta")
            }
            OverflowAnswer.NEXT_PACKAGE -> {
                val rest = usage.remaining
                if (rest > 0) dao.insertEntry(Entry(productId = product.id, packageId = pkg.id, grams = rest, kind = kind, mealLogId = mealLogId))
                dao.updatePackage(pkg.copy(closedAt = System.currentTimeMillis()))
                // kolejna paczka: najpierw z zapasu, a jak brak – nowa
                val next = dao.openPackageFor(product.id)?.let { ensureOpened(it) }
                val newId = next?.id ?: dao.insertPackage(FoodPackage(productId = product.id, weight = product.packageWeight, purchasedAt = System.currentTimeMillis()))
                dao.insertEntry(Entry(productId = product.id, packageId = newId, grams = grams - rest, kind = kind, mealLogId = mealLogId))
                toast(if (next != null) "Stara paczka zamknięta, otwarto paczkę z zapasu" else "Stara paczka zamknięta, otwarto nową")
            }
            OverflowAnswer.CORRECT -> return false
        }
        return true
    }

    fun eatFromPackage(pkgId: Long, grams: Double, onDone: (Boolean) -> Unit = {}) = viewModelScope.launch {
        val pkg = dao.pkg(pkgId) ?: return@launch
        val product = dao.product(pkg.productId) ?: return@launch
        onDone(addToPackage(product, pkg, grams, EntryKind.EATEN))
    }

    fun giveFromPackage(pkgId: Long, grams: Double) = viewModelScope.launch {
        val pkg = dao.pkg(pkgId) ?: return@launch
        val usage = usageOf(pkg, dao.entriesOfPackage(pkgId))
        val g = minOf(grams, usage.remaining)
        if (g <= 0) { toast("W paczce nic nie zostało"); return@launch }
        dao.insertEntry(Entry(productId = pkg.productId, packageId = pkgId, grams = g, kind = EntryKind.GIVEN))
        toast("Odliczono ${Math.round(g)} g – poczęstunek")
    }

    /**
     * Ustawia łączne zużycie paczki (suwak). Wzrost = nowy wpis "zjedzone".
     * Spadek = korekta: zmniejsza najnowsze wpisy tej paczki (od końca), żeby historia dni się zgadzała.
     */
    fun setPackageUsed(pkgId: Long, newUsed: Double) = viewModelScope.launch {
        val pkg = dao.pkg(pkgId) ?: return@launch
        val entries = dao.entriesOfPackage(pkgId)
        val usage = usageOf(pkg, entries)
        val diff = newUsed - usage.used
        if (diff > 0.5) {
            dao.insertEntry(Entry(productId = pkg.productId, packageId = pkgId, grams = diff, kind = EntryKind.EATEN))
        } else if (diff < -0.5) {
            var toRemove = -diff
            val ordered = entries.sortedWith(compareBy<Entry>({ if (it.kind == EntryKind.EATEN) 0 else 1 }, { -it.timestamp }))
            for (e in ordered) {
                if (toRemove <= 0) break
                if (e.grams <= toRemove + 0.01) { dao.deleteEntry(e); toRemove -= e.grams }
                else { dao.updateEntry(e.copy(grams = e.grams - toRemove)); toRemove = 0.0 }
            }
            toast("Skorygowano paczkę")
        }
    }

    fun closePackage(pkgId: Long, remainderEaten: Boolean) = viewModelScope.launch {
        val pkg = dao.pkg(pkgId) ?: return@launch
        val usage = usageOf(pkg, dao.entriesOfPackage(pkgId))
        if (usage.remaining > 0.5) {
            dao.insertEntry(
                Entry(
                    productId = pkg.productId, packageId = pkgId, grams = usage.remaining,
                    kind = if (remainderEaten) EntryKind.REMAINDER else EntryKind.WASTED,
                )
            )
        }
        dao.updatePackage(pkg.copy(closedAt = System.currentTimeMillis()))
        toast(if (remainderEaten && usage.remaining > 0.5) "Paczka zamknięta – doliczono ${Math.round(usage.remaining)} g" else "Paczka zamknięta")
    }

    fun openPackage(productId: Long, weight: Double) = viewModelScope.launch {
        val existing = dao.openPackageFor(productId)
        if (existing?.isOpened == true) { toast("Ten produkt ma już otwartą paczkę"); return@launch }
        if (existing != null) { ensureOpened(existing); toast("Otwarto paczkę z zapasu"); return@launch }
        dao.insertPackage(FoodPackage(productId = productId, weight = weight, purchasedAt = System.currentTimeMillis()))
        toast("Rozpoczęto paczkę")
    }

    /** Dodaje kupioną sztukę (instancję) do zapasu albo od razu otwartą. */
    fun addInstance(productId: Long, weight: Double, purchasedAt: Long?, expiresAt: Long?, opened: Boolean, count: Int = 1) = viewModelScope.launch {
        repeat(count.coerceIn(1, 50)) {
            dao.insertPackage(
                FoodPackage(
                    productId = productId, weight = weight, isOpened = opened && it == 0,
                    purchasedAt = purchasedAt, expiresAt = expiresAt,
                )
            )
        }
        toast(if (count > 1) "Dodano $count sztuk" else if (opened) "Dodano i otwarto" else "Dodano do zapasu")
    }

    fun openInstance(pkgId: Long) = viewModelScope.launch { dao.pkg(pkgId)?.let { ensureOpened(it); toast("Otwarto") } }

    fun updateInstance(p: FoodPackage) = viewModelScope.launch { dao.updatePackage(p) }

    /** Usuwa sztukę z zapasu (np. dodana przez pomyłkę). Wpisy zostają w historii bez paczki. */
    fun deleteInstance(pkgId: Long) = viewModelScope.launch {
        val pkg = dao.pkg(pkgId) ?: return@launch
        val entries = dao.entriesOfPackage(pkgId)
        if (entries.isEmpty()) dao.deletePackage(pkg) else dao.updatePackage(pkg.copy(closedAt = System.currentTimeMillis()))
    }

    // ---------------------------------------------------------------- Zjedzone posiłki

    suspend fun startMealLog(name: String, mealId: Long?): Long = dao.insertMealLog(MealLog(mealId = mealId, name = name))

    fun deleteMealLog(id: Long) = viewModelScope.launch {
        dao.entriesOfMealLog(id).forEach { dao.deleteEntry(it) }
        dao.deleteMealLog(id)
    }

    fun renameMealLog(log: MealLog) = viewModelScope.launch { dao.updateMealLog(log) }

    // ---------------------------------------------------------------- Aktualizacje

    private val prefs = app.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
    private val _update = MutableStateFlow<com.fitcounter.data.UpdateChecker.Update?>(null)
    val update: StateFlow<com.fitcounter.data.UpdateChecker.Update?> = _update.asStateFlow()
    private val _previewChannel = MutableStateFlow(prefs.getBoolean("preview_channel", true))
    val previewChannel: StateFlow<Boolean> = _previewChannel.asStateFlow()

    fun setPreviewChannel(on: Boolean) { prefs.edit().putBoolean("preview_channel", on).apply(); _previewChannel.value = on }

    fun checkForUpdates(manual: Boolean) = viewModelScope.launch {
        val u = com.fitcounter.data.UpdateChecker.check(_previewChannel.value)
        if (u != null) _update.value = u else if (manual) toast("Masz najnowszą wersję (build ${com.fitcounter.BuildConfig.VERSION_CODE})")
    }

    fun dismissUpdate() { _update.value = null }

    // ---------------------------------------------------------------- Automatyczne dostrajanie celu

    /**
     * Raz na tydzień (albo na żądanie) porównuje zmianę wagi z tym, co jesz, i koryguje cel kalorii
     * pod zaplanowane tempo. Działa tylko z włączonym przełącznikiem (lub force).
     */
    fun maybeAutoTune(force: Boolean = false) = viewModelScope.launch {
        val d = data.first { it.loaded }
        val g = d.goals
        if (!force && !g.autoTune) return@launch
        val now = System.currentTimeMillis()
        if (!force && g.lastTunedAt != null && now - g.lastTunedAt < 7 * 86_400_000L) return@launch
        val daily = com.fitcounter.logic.Stats.dailyTotals(d.entries, d.productsById)
        val r = com.fitcounter.logic.Energy.autoTune(g, d.weights, daily)
        if (r == null) {
            if (force) toast("Za mało danych: potrzeba min. 2 pomiarów wagi z ostatnich 4 tygodni (6+ dni odstępu) i jedzenia wpisanego w większość dni")
            return@launch
        }
        val w = d.latestWeight?.kg ?: 75.0
        if (r.newKcal != g.kcal) {
            val (p, f, c) = com.fitcounter.logic.Energy.macrosFor(r.newKcal, w, g.weeklyChangeKg < 0)
            dao.saveGoals(g.copy(kcal = r.newKcal, protein = Math.round(p).toDouble(), fat = Math.round(f).toDouble(), carbs = Math.round(c).toDouble(), lastTunedAt = now))
            toast("Dostrojono cel: ${g.kcal.fmt()} → ${r.newKcal.fmt()} kcal (realne zapotrzebowanie ≈ ${r.observedTdee.fmt()} kcal)")
        } else {
            dao.saveGoals(g.copy(lastTunedAt = now))
            if (force) toast("Cel pasuje do tempa – bez zmian (realne zapotrzebowanie ≈ ${r.observedTdee.fmt()} kcal)")
        }
    }

    // ---------------------------------------------------------------- Waga

    fun addWeight(kg: Double) = viewModelScope.launch { dao.insertWeight(WeightEntry(kg = kg)); toast("Zapisano wagę ${kg.fmt(1)} kg") }
    fun deleteWeight(w: WeightEntry) = viewModelScope.launch { dao.deleteWeight(w) }

    // ---------------------------------------------------------------- Kopia zapasowa

    fun exportBackup(uri: android.net.Uri, full: Boolean) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        val msg = runCatching {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ctx.contentResolver.openOutputStream(uri)!!.use { Backup.export(ctx, it, full) }
            }
        }.getOrElse { "Błąd eksportu: ${it.message}" }
        toast(msg)
    }

    fun importBackup(uri: android.net.Uri) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        val msg = runCatching {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ctx.contentResolver.openInputStream(uri)!!.use { Backup.import(ctx, it) }
            }
        }.getOrElse { "Błąd importu: ${it.message}" }
        toast(msg)
    }

    fun updatePackageWeight(pkgId: Long, weight: Double) = viewModelScope.launch {
        dao.pkg(pkgId)?.let { dao.updatePackage(it.copy(weight = weight)) }
    }

    fun deleteEntry(e: Entry) = viewModelScope.launch { dao.deleteEntry(e) }
    fun updateEntry(e: Entry) = viewModelScope.launch { dao.updateEntry(e) }

    // ---------------------------------------------------------------- Produkty

    suspend fun productByBarcode(code: String) = dao.productByBarcode(code)

    suspend fun saveProduct(p: Product): Long =
        if (p.id == 0L) dao.insertProduct(p) else { dao.updateProduct(p); p.id }

    fun deleteProduct(id: Long) = viewModelScope.launch {
        dao.product(id)?.imagePath?.let { runCatching { File(it).delete() } }
        dao.deleteEntriesOf(id)
        dao.deletePackagesOf(id)
        dao.deleteMealItemsOfProduct(id)
        dao.deleteProduct(id)
    }

    // ---------------------------------------------------------------- Posiłki

    suspend fun saveMeal(meal: Meal, items: List<Pair<Long, Double>>): Long {
        val id = if (meal.id == 0L) dao.insertMeal(meal) else { dao.updateMeal(meal); meal.id }
        dao.deleteMealItems(id)
        dao.insertMealItems(items.mapIndexed { i, (pid, g) -> MealItem(mealId = id, productId = pid, grams = g, position = i) })
        return id
    }

    fun deleteMeal(id: Long) = viewModelScope.launch { dao.deleteMealItems(id); dao.deleteMeal(id) }

    // ---------------------------------------------------------------- Cele

    fun saveGoals(g: Goals) = viewModelScope.launch { dao.saveGoals(g); toast("Zapisano cele") }

    // ---------------------------------------------------------------- Dane demonstracyjne

    fun seedDemo() = viewModelScope.launch {
        if (data.value.products.isNotEmpty()) { toast("Baza nie jest pusta – pominięto dane demo"); return@launch }
        val day = 24 * 3600 * 1000L
        val now = System.currentTimeMillis()
        val ids = listOf(
            Product(name = "Płatki owsiane", brand = "Demo", kcal = 372.0, protein = 13.5, fat = 7.0, saturatedFat = 1.2, carbs = 58.7, sugars = 1.1, fiber = 10.0, salt = 0.01, packageWeight = 500.0, ingredients = "płatki owsiane 100%"),
            Product(name = "Skyr naturalny", brand = "Demo", kcal = 64.0, protein = 11.0, fat = 0.2, saturatedFat = 0.1, carbs = 4.0, sugars = 4.0, fiber = 0.0, salt = 0.1, packageWeight = 450.0),
            Product(name = "Masło orzechowe", brand = "Demo", kcal = 612.0, protein = 25.0, fat = 50.0, saturatedFat = 8.0, carbs = 12.0, sugars = 5.0, fiber = 6.0, salt = 0.6, packageWeight = 350.0),
            Product(name = "Pierś z kurczaka", brand = "Demo", kcal = 98.0, protein = 21.5, fat = 1.3, saturatedFat = 0.4, carbs = 0.0, sugars = 0.0, fiber = 0.0, salt = 0.15, packageWeight = 600.0),
            Product(name = "Ryż basmati", brand = "Demo", kcal = 351.0, protein = 8.0, fat = 0.9, saturatedFat = 0.2, carbs = 77.0, sugars = 0.2, fiber = 1.4, salt = 0.0, packageWeight = 1000.0),
            Product(name = "Czekolada gorzka 70%", brand = "Demo", kcal = 566.0, protein = 8.4, fat = 41.0, saturatedFat = 25.0, carbs = 33.0, sugars = 28.0, fiber = 11.0, salt = 0.02, packageWeight = 100.0, ingredients = "miazga kakaowa, cukier, tłuszcz kakaowy, emulgator: lecytyna sojowa, aromat"),
        ).map { dao.insertProduct(it) }
        val pk1 = dao.insertPackage(FoodPackage(productId = ids[0], weight = 500.0, openedAt = now - 6 * day))
        val pk2 = dao.insertPackage(FoodPackage(productId = ids[1], weight = 450.0, openedAt = now - day))
        val pk3 = dao.insertPackage(FoodPackage(productId = ids[5], weight = 100.0, openedAt = now - 2 * day))
        for (d in 6 downTo 1) {
            val t = now - d * day
            dao.insertEntry(Entry(productId = ids[0], packageId = if (d < 5) pk1 else null, grams = 60.0, timestamp = t))
            dao.insertEntry(Entry(productId = ids[3], grams = 180.0 + d * 10, timestamp = t + 3600_000))
            dao.insertEntry(Entry(productId = ids[4], grams = 90.0 + d * 5, timestamp = t + 3600_000))
            dao.insertEntry(Entry(productId = ids[2], grams = 20.0 + d * 3, timestamp = t + 7200_000))
            if (d % 2 == 0) dao.insertEntry(Entry(productId = ids[5], packageId = pk3, grams = 12.0, timestamp = t + 9000_000))
        }
        dao.insertEntry(Entry(productId = ids[1], packageId = pk2, grams = 150.0, timestamp = now - 3600_000))
        dao.insertEntry(Entry(productId = ids[1], packageId = pk2, grams = 50.0, timestamp = now - 1800_000, kind = EntryKind.GIVEN))
        dao.insertEntry(Entry(productId = ids[0], packageId = pk1, grams = 50.0, timestamp = now - 3000_000))
        // v0.2: produkty na sztuki, na wagę, zapas z datą ważności, gotowy posiłek, posiłek w historii, waga
        val bread = dao.insertProduct(Product(name = "Chleb żytni", brand = "Demo", kcal = 230.0, protein = 6.5, fat = 1.5, carbs = 45.0, sugars = 2.5, fiber = 6.0, salt = 1.1, packageWeight = 500.0, kind = ProductKind.PIECES, pieces = 14))
        val ham = dao.insertProduct(Product(name = "Szynka z indyka", brand = "Demo", kcal = 105.0, protein = 20.0, fat = 2.5, carbs = 1.0, sugars = 0.5, salt = 2.0, packageWeight = 0.0, kind = ProductKind.BY_WEIGHT))
        val burger = dao.insertProduct(Product(name = "Zestaw burger + frytki", brand = "Fast food", kcal = 1050.0, protein = 38.0, fat = 50.0, carbs = 110.0, sugars = 12.0, fiber = 8.0, salt = 4.2, packageWeight = 100.0, kind = ProductKind.READY_MEAL))
        val breadPkg = dao.insertPackage(FoodPackage(productId = bread, weight = 500.0, openedAt = now - day, purchasedAt = now - day, expiresAt = now + 3 * day))
        dao.insertPackage(FoodPackage(productId = ham, weight = 230.0, isOpened = false, purchasedAt = now - day, expiresAt = now + 2 * day))
        dao.insertPackage(FoodPackage(productId = ids[1], weight = 450.0, isOpened = false, purchasedAt = now - day, expiresAt = now + 9 * day))
        dao.insertEntry(Entry(productId = burger, grams = 100.0, timestamp = now - 3 * day + 5 * 3600_000))
        val log = dao.insertMealLog(MealLog(name = "Kanapki", timestamp = now - 2400_000))
        dao.insertEntry(Entry(productId = bread, packageId = breadPkg, grams = 500.0 / 14 * 3, timestamp = now - 2400_000, mealLogId = log))
        dao.insertEntry(Entry(productId = ids[3], grams = 60.0, timestamp = now - 2400_000, mealLogId = log))
        for (d in 20 downTo 0 step 2) dao.insertWeight(WeightEntry(timestamp = now - d * day, kg = 84.0 - (20 - d) * 0.06 + (d % 3) * 0.2))

        val mealId = dao.insertMeal(Meal(name = "Owsianka"))
        dao.insertMealItems(listOf(
            MealItem(mealId = mealId, productId = ids[0], grams = 60.0, position = 0),
            MealItem(mealId = mealId, productId = ids[1], grams = 150.0, position = 1),
            MealItem(mealId = mealId, productId = ids[2], grams = 20.0, position = 2),
        ))
        toast("Dodano dane demonstracyjne")
    }
}
