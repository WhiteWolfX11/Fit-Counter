package com.fitcounter.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitcounter.data.AppDatabase
import com.fitcounter.data.Entry
import com.fitcounter.data.EntryKind
import com.fitcounter.data.FoodPackage
import com.fitcounter.data.Goals
import com.fitcounter.data.Meal
import com.fitcounter.data.MealItem
import com.fitcounter.data.Product
import com.fitcounter.logic.Nutrients
import com.fitcounter.logic.PackageUsage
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
    val loaded: Boolean = false,
) {
    val productsById: Map<Long, Product> by lazy { products.associateBy { it.id } }
    val openPackages: List<FoodPackage> by lazy { packages.filter { it.isOpen } }

    fun usage(pkg: FoodPackage): PackageUsage = usageOf(pkg, entries)
    fun openPackageOf(productId: Long): FoodPackage? =
        packages.filter { it.productId == productId && it.isOpen }.minByOrNull { it.openedAt }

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
        dao.meals(), dao.mealItems(), dao.goals(),
    ) { (p, pk, e), m, mi, g ->
        AppData(p, pk, e, m, mi, g ?: Goals(), loaded = true)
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
    suspend fun logFood(productId: Long, grams: Double, openNewIfNone: Boolean, kind: Int = EntryKind.EATEN): Boolean {
        if (grams <= 0) return false
        val product = dao.product(productId) ?: return false
        var pkg = dao.openPackageFor(productId)
        if (pkg == null) {
            if (!openNewIfNone) {
                dao.insertEntry(Entry(productId = productId, packageId = null, grams = grams, kind = kind))
                return true
            }
            val id = dao.insertPackage(FoodPackage(productId = productId, weight = product.packageWeight))
            pkg = dao.pkg(id)!!
        }
        return addToPackage(product, pkg, grams, kind)
    }

    private suspend fun addToPackage(product: Product, pkg: FoodPackage, grams: Double, kind: Int): Boolean {
        val usage = usageOf(pkg, dao.entriesOfPackage(pkg.id))
        if (grams <= usage.remaining + 0.5) {
            dao.insertEntry(Entry(productId = product.id, packageId = pkg.id, grams = grams, kind = kind))
            return true
        }
        when (ask(OverflowQuestion(product, usage, grams))) {
            OverflowAnswer.CLOSE_PACKAGE -> {
                dao.insertEntry(Entry(productId = product.id, packageId = pkg.id, grams = grams, kind = kind))
                dao.updatePackage(pkg.copy(closedAt = System.currentTimeMillis()))
                toast("Paczka „${product.name}” zamknięta")
            }
            OverflowAnswer.NEXT_PACKAGE -> {
                val rest = usage.remaining
                if (rest > 0) dao.insertEntry(Entry(productId = product.id, packageId = pkg.id, grams = rest, kind = kind))
                dao.updatePackage(pkg.copy(closedAt = System.currentTimeMillis()))
                val newId = dao.insertPackage(FoodPackage(productId = product.id, weight = product.packageWeight))
                dao.insertEntry(Entry(productId = product.id, packageId = newId, grams = grams - rest, kind = kind))
                toast("Stara paczka zamknięta, otwarto nową")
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
        if (dao.openPackageFor(productId) != null) { toast("Ten produkt ma już otwartą paczkę"); return@launch }
        dao.insertPackage(FoodPackage(productId = productId, weight = weight))
        toast("Rozpoczęto paczkę")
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
            Product(name = "Płatki owsiane", brand = "Demo", kcal = 372.0, protein = 13.5, fat = 7.0, saturatedFat = 1.2, carbs = 58.7, sugars = 1.1, fiber = 10.0, salt = 0.01, packageWeight = 500.0),
            Product(name = "Skyr naturalny", brand = "Demo", kcal = 64.0, protein = 11.0, fat = 0.2, saturatedFat = 0.1, carbs = 4.0, sugars = 4.0, fiber = 0.0, salt = 0.1, packageWeight = 450.0),
            Product(name = "Masło orzechowe", brand = "Demo", kcal = 612.0, protein = 25.0, fat = 50.0, saturatedFat = 8.0, carbs = 12.0, sugars = 5.0, fiber = 6.0, salt = 0.6, packageWeight = 350.0),
            Product(name = "Pierś z kurczaka", brand = "Demo", kcal = 98.0, protein = 21.5, fat = 1.3, saturatedFat = 0.4, carbs = 0.0, sugars = 0.0, fiber = 0.0, salt = 0.15, packageWeight = 600.0),
            Product(name = "Ryż basmati", brand = "Demo", kcal = 351.0, protein = 8.0, fat = 0.9, saturatedFat = 0.2, carbs = 77.0, sugars = 0.2, fiber = 1.4, salt = 0.0, packageWeight = 1000.0),
            Product(name = "Czekolada gorzka 70%", brand = "Demo", kcal = 566.0, protein = 8.4, fat = 41.0, saturatedFat = 25.0, carbs = 33.0, sugars = 28.0, fiber = 11.0, salt = 0.02, packageWeight = 100.0),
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
        val mealId = dao.insertMeal(Meal(name = "Owsianka"))
        dao.insertMealItems(listOf(
            MealItem(mealId = mealId, productId = ids[0], grams = 60.0, position = 0),
            MealItem(mealId = mealId, productId = ids[1], grams = 150.0, position = 1),
            MealItem(mealId = mealId, productId = ids[2], grams = 20.0, position = 2),
        ))
        toast("Dodano dane demonstracyjne")
    }
}
