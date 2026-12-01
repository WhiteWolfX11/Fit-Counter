package com.fitcounter.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

object ProductKind {
    /** Paczka o stałej gramaturze (np. płatki 500 g). */
    const val PACKAGE = 0
    /** Paczka z porcjami / sztukami (np. chleb – kromki, ciastka). */
    const val PIECES = 1
    /** Kupowany na wagę, bez stałej gramatury (wędlina, ser). Waga podawana przy zakupie. */
    const val BY_WEIGHT = 2
    /** Gotowy posiłek (np. fast food) – wartości na 1 porcję, packageWeight = 100 "g" = 1 porcja. */
    const val READY_MEAL = 3
}

/** Produkt w bazie (definicja). Wartości odżywcze zawsze na 100 g (dla gotowych posiłków – na porcję). */
@Serializable
@Entity(tableName = "products", indices = [Index("barcode")])
data class Product(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val brand: String = "",
    val barcode: String? = null,
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val fat: Double = 0.0,
    val saturatedFat: Double = 0.0,
    val carbs: Double = 0.0,
    val sugars: Double = 0.0,
    val fiber: Double = 0.0,
    val salt: Double = 0.0,
    /** Gramatura całej paczki (g). */
    val packageWeight: Double = 100.0,
    /** Zdjęcie produktu po usunięciu tła (plik w pamięci aplikacji). */
    val imagePath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val kind: Int = ProductKind.PACKAGE,
    /** Liczba sztuk/porcji w paczce (dla PIECES). */
    @ColumnInfo(defaultValue = "0") val pieces: Int = 0,
    /** Skład produktu (tekst z OCR, edytowalny) – podstawa oceny. */
    val ingredients: String? = null,
) {
    val pieceWeight get() = if (pieces > 0) packageWeight / pieces else 0.0
    val isReadyMeal get() = kind == ProductKind.READY_MEAL
}

/**
 * Posiadana sztuka produktu (instancja): kupiona paczka, kawałek sera itp.
 * Może być nieotwarta (w zapasie), otwarta albo zakończona (closedAt).
 */
@Serializable
@Entity(tableName = "packages", indices = [Index("productId")])
data class FoodPackage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val weight: Double,
    val openedAt: Long = System.currentTimeMillis(),
    val closedAt: Long? = null,
    /** false = leży w zapasie, jeszcze nieotwarta. */
    @ColumnInfo(defaultValue = "1") val isOpened: Boolean = true,
    val purchasedAt: Long? = null,
    val expiresAt: Long? = null,
) {
    /** Paczka nie jest zakończona (otwarta albo w zapasie). */
    val isOpen get() = closedAt == null
    val isActiveOpened get() = closedAt == null && isOpened
}

object EntryKind {
    /** Zjedzone przeze mnie. */
    const val EATEN = 0
    /** Poczęstowałem kogoś – nie liczy się do moich kalorii. */
    const val GIVEN = 1
    /** Reszta doliczona przy zamknięciu paczki – liczy się jako zjedzone. */
    const val REMAINDER = 2
    /** Reszta wyrzucona przy zamknięciu – nie liczy się. */
    const val WASTED = 3

    fun countsAsEaten(kind: Int) = kind == EATEN || kind == REMAINDER
}

/** Pojedynczy wpis w dzienniku. */
@Serializable
@Entity(tableName = "entries", indices = [Index("timestamp"), Index("packageId"), Index("productId")])
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val packageId: Long? = null,
    val grams: Double,
    val timestamp: Long = System.currentTimeMillis(),
    val kind: Int = EntryKind.EATEN,
    /** Wpis należy do zjedzonego posiłku (grupowanie w historii). */
    val mealLogId: Long? = null,
)

/** Zjedzony posiłek – grupuje wpisy w historii. */
@Serializable
@Entity(tableName = "meal_logs")
data class MealLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mealId: Long? = null,
    val name: String,
    val timestamp: Long = System.currentTimeMillis(),
)

/** Zapisany posiłek (szablon) – lista produktów w ustalonej kolejności. */
@Serializable
@Entity(tableName = "meals")
data class Meal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Serializable
@Entity(tableName = "meal_items", indices = [Index("mealId")])
data class MealItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mealId: Long,
    val productId: Long,
    val grams: Double,
    val position: Int,
)

/** Dzienne zapotrzebowanie. */
@Serializable
@Entity(tableName = "goals")
data class Goals(
    @PrimaryKey val id: Int = 1,
    val kcal: Double = 2200.0,
    val protein: Double = 130.0,
    val fat: Double = 70.0,
    val carbs: Double = 250.0,
    val fiber: Double = 30.0,
    val sugarsMax: Double = 50.0,
    val saltMax: Double = 5.0,
    // Profil i tempo (kalkulator + automatyczne dostrajanie)
    @ColumnInfo(defaultValue = "1") val male: Boolean = true,
    @ColumnInfo(defaultValue = "30") val age: Int = 30,
    @ColumnInfo(defaultValue = "180") val heightCm: Double = 180.0,
    @ColumnInfo(defaultValue = "1.55") val activity: Double = 1.55,
    /** Planowana zmiana masy na tydzień (kg, ujemna = chudnięcie). */
    @ColumnInfo(defaultValue = "0") val weeklyChangeKg: Double = 0.0,
    val targetWeightKg: Double? = null,
    @ColumnInfo(defaultValue = "0") val autoTune: Boolean = false,
    /** Kiedy ostatnio automatycznie skorygowano cel. */
    val lastTunedAt: Long? = null,
)

/** Pomiar masy ciała. */
@Serializable
@Entity(tableName = "weights", indices = [Index("timestamp")])
data class WeightEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val kg: Double,
)
