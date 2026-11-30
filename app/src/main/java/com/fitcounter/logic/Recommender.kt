package com.fitcounter.logic

import com.fitcounter.data.Product
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class Candidate(val product: Product, val maxGrams: Double, val isOpen: Boolean)

data class Suggestion(
    val items: List<Pair<Product, Double>>,
    val total: Nutrients,
    /** 0..100 – jak dobrze kombinacja domyka zapotrzebowanie. */
    val matchPercent: Int,
)

/**
 * Dobiera produkty (1–3), których zjedzenie najlepiej domknie pozostałe kalorie i makroskładniki.
 * Dla każdej kombinacji rozwiązuje problem najmniejszych kwadratów z ograniczeniami 0..max g
 * (spadek po współrzędnych), a potem wybiera najlepsze wyniki.
 */
object Recommender {
    private val weights = doubleArrayOf(1.0, 1.0, 0.6, 0.6) // kcal, białko, tłuszcz, węglowodany

    fun suggest(remaining: Nutrients, goal: Nutrients, candidates: List<Candidate>, limit: Int = 5): List<Suggestion> {
        val target = doubleArrayOf(
            max(0.0, remaining.kcal), max(0.0, remaining.protein), max(0.0, remaining.fat), max(0.0, remaining.carbs),
        )
        if (target[0] < 40) return emptyList()
        val scale = doubleArrayOf(
            max(goal.kcal, 1.0), max(goal.protein, 1.0), max(goal.fat, 1.0), max(goal.carbs, 1.0),
        )
        val t = DoubleArray(4) { target[it] / scale[it] * sqrt(weights[it]) }
        val usable = candidates.filter { it.product.kcal > 0 && it.maxGrams >= 10 }
        if (usable.isEmpty()) return emptyList()

        fun vec(p: Product) = DoubleArray(4) {
            val v = when (it) { 0 -> p.kcal; 1 -> p.protein; 2 -> p.fat; else -> p.carbs }
            v / 100.0 / scale[it] * sqrt(weights[it])
        }
        val vecs = usable.associateWith { vec(it.product) }

        fun solve(combo: List<Candidate>): Pair<DoubleArray, Double> {
            val a = combo.map { vecs.getValue(it) }
            val x = DoubleArray(combo.size)
            repeat(40) {
                for (j in combo.indices) {
                    val r = DoubleArray(4) { i -> t[i] - a.indices.sumOf { k -> if (k == j) 0.0 else a[k][i] * x[k] } }
                    val aa = a[j].sumOf { it * it }
                    if (aa <= 0) continue
                    val best = (0 until 4).sumOf { a[j][it] * r[it] } / aa
                    x[j] = min(combo[j].maxGrams, max(0.0, best))
                }
            }
            for (j in x.indices) x[j] = ((x[j] / 5).roundToInt() * 5).toDouble()
            val err = (0 until 4).sumOf { i ->
                val d = t[i] - a.indices.sumOf { k -> a[k][i] * x[k] }
                d * d
            }
            return x to err
        }

        val norm = t.sumOf { it * it }
        val results = mutableListOf<Triple<List<Pair<Candidate, Double>>, Double, Double>>()
        fun consider(combo: List<Candidate>) {
            val (x, err) = solve(combo)
            if (x.any { it < 10 }) return
            // Lekka premia dla już otwartych paczek – warto je dojeść.
            val bonus = combo.count { it.isOpen } * 0.02 * norm
            results += Triple(combo.zip(x.toList()), err - bonus, err)
        }

        usable.forEach { consider(listOf(it)) }
        val top = usable.sortedBy { c -> solve(listOf(c)).second }.take(22)
        for (i in top.indices) for (j in i + 1 until top.size) {
            consider(listOf(top[i], top[j]))
            for (k in j + 1 until top.size) consider(listOf(top[i], top[j], top[k]))
        }

        return results.sortedBy { it.second }
            .distinctBy { r -> r.first.map { it.first.product.id }.sorted() }
            .take(limit)
            .map { (items, _, rawErr) ->
                val list = items.map { it.first.product to it.second }
                val total = list.fold(Nutrients.ZERO) { acc, (p, g) -> acc + p.forGrams(g) }
                val pct = (100 * (1 - sqrt(max(0.0, rawErr) / norm))).coerceIn(0.0, 100.0)
                Suggestion(list, total, pct.roundToInt())
            }
    }
}
