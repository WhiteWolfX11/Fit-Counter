package com.fitcounter.logic

import com.fitcounter.data.Entry
import com.fitcounter.data.EntryKind
import com.fitcounter.data.FoodPackage
import com.fitcounter.data.Goals
import com.fitcounter.data.Product
import kotlin.math.max

data class Nutrients(
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val fat: Double = 0.0,
    val carbs: Double = 0.0,
    val sugars: Double = 0.0,
    val fiber: Double = 0.0,
    val salt: Double = 0.0,
    val saturatedFat: Double = 0.0,
) {
    operator fun plus(o: Nutrients) = Nutrients(
        kcal + o.kcal, protein + o.protein, fat + o.fat, carbs + o.carbs,
        sugars + o.sugars, fiber + o.fiber, salt + o.salt, saturatedFat + o.saturatedFat,
    )

    operator fun times(f: Double) = Nutrients(
        kcal * f, protein * f, fat * f, carbs * f, sugars * f, fiber * f, salt * f, saturatedFat * f,
    )

    companion object {
        val ZERO = Nutrients()
    }
}

fun Product.per100() = Nutrients(kcal, protein, fat, carbs, sugars, fiber, salt, saturatedFat)
fun Product.forGrams(grams: Double) = per100() * (grams / 100.0)

fun Goals.asNutrients() = Nutrients(kcal = kcal, protein = protein, fat = fat, carbs = carbs, fiber = fiber, sugars = sugarsMax, salt = saltMax)

/** Bilans paczki na podstawie wpisów. */
data class PackageUsage(
    val pkg: FoodPackage,
    val eaten: Double,
    val given: Double,
    val wasted: Double,
) {
    val used get() = eaten + given + wasted
    val remaining get() = max(0.0, pkg.weight - used)
    val fraction get() = if (pkg.weight <= 0) 0.0 else (used / pkg.weight)
    val eatenFraction get() = if (pkg.weight <= 0) 0.0 else (eaten / pkg.weight)
    val givenFraction get() = if (pkg.weight <= 0) 0.0 else ((given + wasted) / pkg.weight)
}

fun usageOf(pkg: FoodPackage, entries: List<Entry>): PackageUsage {
    var eaten = 0.0
    var given = 0.0
    var wasted = 0.0
    for (e in entries) {
        if (e.packageId != pkg.id) continue
        when (e.kind) {
            EntryKind.EATEN, EntryKind.REMAINDER -> eaten += e.grams
            EntryKind.GIVEN -> given += e.grams
            EntryKind.WASTED -> wasted += e.grams
        }
    }
    return PackageUsage(pkg, eaten, given, wasted)
}

fun Double.fmt(decimals: Int = 0): String =
    if (decimals == 0) Math.round(this).toString()
    else String.format(java.util.Locale("pl", "PL"), "%.${decimals}f", this)

/** Parsowanie liczby wpisanej po polsku ("12,5"). */
fun String.toAmount(): Double? = trim().replace(',', '.').replace(" ", "").toDoubleOrNull()
