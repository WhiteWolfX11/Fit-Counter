package com.fitcounter.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Produkt w bazie. Wartości odżywcze zawsze na 100 g. */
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
)

/** Rozpoczęta (otwarta) paczka danego produktu. */
@Entity(tableName = "packages", indices = [Index("productId")])
data class FoodPackage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val weight: Double,
    val openedAt: Long = System.currentTimeMillis(),
    val closedAt: Long? = null,
) {
    val isOpen get() = closedAt == null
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
@Entity(tableName = "entries", indices = [Index("timestamp"), Index("packageId"), Index("productId")])
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val packageId: Long? = null,
    val grams: Double,
    val timestamp: Long = System.currentTimeMillis(),
    val kind: Int = EntryKind.EATEN,
)

/** Zapisany posiłek (szablon) – lista produktów w ustalonej kolejności. */
@Entity(tableName = "meals")
data class Meal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(tableName = "meal_items", indices = [Index("mealId")])
data class MealItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mealId: Long,
    val productId: Long,
    val grams: Double,
    val position: Int,
)

/** Dzienne zapotrzebowanie. */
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
)
