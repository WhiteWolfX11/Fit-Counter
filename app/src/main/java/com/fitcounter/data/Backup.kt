package com.fitcounter.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupData(
    val format: Int = 2,
    /** "products" = sama baza produktów, "full" = pełna kopia. */
    val scope: String,
    val createdAt: Long = System.currentTimeMillis(),
    val products: List<Product> = emptyList(),
    val packages: List<FoodPackage> = emptyList(),
    val entries: List<Entry> = emptyList(),
    val meals: List<Meal> = emptyList(),
    val mealItems: List<MealItem> = emptyList(),
    val mealLogs: List<MealLog> = emptyList(),
    val goals: List<Goals> = emptyList(),
    val weights: List<WeightEntry> = emptyList(),
)

/** Eksport/import: plik ZIP z data.json i zdjęciami produktów. */
object Backup {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }

    suspend fun export(context: Context, out: OutputStream, full: Boolean): String {
        val dao = AppDatabase.get(context).dao()
        val products = dao.allProducts()
        val data = if (full) BackupData(
            scope = "full", products = products, packages = dao.allPackages(), entries = dao.allEntries(),
            meals = dao.allMeals(), mealItems = dao.allMealItems(), mealLogs = dao.allMealLogs(), goals = dao.allGoals(),
            weights = dao.allWeights(),
        ) else BackupData(scope = "products", products = products)

        ZipOutputStream(out.buffered()).use { zip ->
            // ścieżki zdjęć zapisujemy względnie (images/<plik>)
            val exported = data.copy(products = data.products.map { p -> p.copy(imagePath = p.imagePath?.let { "images/" + File(it).name }) })
            zip.putNextEntry(ZipEntry("data.json"))
            zip.write(json.encodeToString(BackupData.serializer(), exported).toByteArray())
            zip.closeEntry()
            products.mapNotNull { it.imagePath }.map(::File).filter { it.exists() }.forEach { f ->
                zip.putNextEntry(ZipEntry("images/" + f.name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return if (full) "Zapisano pełną kopię: ${products.size} produktów, ${data.entries.size} wpisów"
        else "Zapisano bazę: ${products.size} produktów"
    }

    /**
     * Pełna kopia zastępuje wszystkie dane. Sama baza produktów jest dołączana
     * (produkty o tym samym kodzie lub nazwie+marce są pomijane).
     */
    suspend fun import(context: Context, input: InputStream): String {
        var data: BackupData? = null
        val images = HashMap<String, ByteArray>()
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val bytes = zip.readBytes()
                if (e.name == "data.json") data = json.decodeFromString(BackupData.serializer(), bytes.decodeToString())
                else if (e.name.startsWith("images/")) images[e.name] = bytes
            }
        }
        val d = data ?: error("To nie jest kopia Fit Counter (brak data.json)")
        val dir = File(context.filesDir, "images").apply { mkdirs() }
        fun restoreImage(rel: String?): String? {
            val bytes = rel?.let { images[it] } ?: return null
            val f = File(dir, UUID.randomUUID().toString() + "_" + File(rel).name)
            f.writeBytes(bytes)
            return f.absolutePath
        }
        val db = AppDatabase.get(context)
        val dao = db.dao()
        return if (d.scope == "full") {
            db.withTransaction {
                dao.wipeEntries(); dao.wipePackages(); dao.wipeMealItems(); dao.wipeMeals(); dao.wipeMealLogs()
                dao.wipeGoals(); dao.wipeProducts(); dao.wipeWeights()
                dao.putProducts(d.products.map { it.copy(imagePath = restoreImage(it.imagePath)) })
                dao.putPackages(d.packages); dao.putEntries(d.entries); dao.putMeals(d.meals)
                dao.putMealItems(d.mealItems); dao.putMealLogs(d.mealLogs); dao.putGoals(d.goals); dao.putWeights(d.weights)
            }
            "Przywrócono pełną kopię: ${d.products.size} produktów, ${d.entries.size} wpisów"
        } else {
            val existing = dao.allProducts()
            var added = 0
            db.withTransaction {
                for (p in d.products) {
                    val dup = existing.any { e ->
                        (p.barcode != null && e.barcode == p.barcode) ||
                            (e.name.equals(p.name, true) && e.brand.equals(p.brand, true))
                    }
                    if (dup) continue
                    dao.insertProduct(p.copy(id = 0, imagePath = restoreImage(p.imagePath)))
                    added++
                }
            }
            "Dodano $added nowych produktów (pominięto ${d.products.size - added} istniejących)"
        }
    }
}
