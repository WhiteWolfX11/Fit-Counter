package com.fitcounter.logic

import com.fitcounter.data.Entry
import com.fitcounter.data.EntryKind
import com.fitcounter.data.Product
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

fun Long.toLocalDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
fun LocalDate.startMillis(zone: ZoneId = ZoneId.systemDefault()) = atStartOfDay(zone).toInstant().toEpochMilli()

data class DayTotal(val date: LocalDate, val n: Nutrients, val entries: Int)

data class StatsSummary(
    val week: List<DayTotal>,           // ostatnie 7 dni, od najstarszego
    val month: List<DayTotal>,          // ostatnie 30 dni
    val avg7: Nutrients,
    val avg30: Nutrients,
    val avgAll: Nutrients,
    val loggedDays: Int,
    val daysInGoal: Int,                // ±10% kcal
    val daysOver: Int,
    val streak: Int,
    val weekBalanceKcal: Double,        // suma (zjedzone - cel) z ostatnich 7 dni (bez dziś)
    val maxDay: DayTotal?,
    val topProducts: List<Pair<Product, Double>>, // kcal w ostatnich 30 dniach
    val givenAwayKcal: Double,
    val totalKcal: Double,
    val macroSplit7: Triple<Double, Double, Double>, // % kcal z B / T / W
)

object Stats {
    fun dailyTotals(entries: List<Entry>, products: Map<Long, Product>, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, DayTotal> {
        val map = HashMap<LocalDate, Pair<Nutrients, Int>>()
        for (e in entries) {
            if (!EntryKind.countsAsEaten(e.kind)) continue
            val p = products[e.productId] ?: continue
            val d = e.timestamp.toLocalDate(zone)
            val cur = map[d] ?: (Nutrients.ZERO to 0)
            map[d] = (cur.first + p.forGrams(e.grams)) to (cur.second + 1)
        }
        return map.mapValues { (d, v) -> DayTotal(d, v.first, v.second) }
    }

    fun summary(entries: List<Entry>, products: Map<Long, Product>, goalKcal: Double, today: LocalDate = LocalDate.now()): StatsSummary {
        val daily = dailyTotals(entries, products)
        fun range(days: Int) = (days - 1 downTo 0).map { today.minusDays(it.toLong()) }.map { daily[it] ?: DayTotal(it, Nutrients.ZERO, 0) }
        val week = range(7)
        val month = range(30)
        // Średnie liczymy tylko z dni z wpisami (puste dni zaniżałyby wynik).
        fun avg(list: List<DayTotal>): Nutrients {
            val logged = list.filter { it.entries > 0 }
            if (logged.isEmpty()) return Nutrients.ZERO
            return logged.fold(Nutrients.ZERO) { a, d -> a + d.n } * (1.0 / logged.size)
        }
        val allLogged = daily.values.filter { it.entries > 0 }
        val pastLogged = allLogged.filter { it.date.isBefore(today) }
        val inGoal = pastLogged.count { goalKcal > 0 && abs(it.n.kcal - goalKcal) <= goalKcal * 0.1 }
        val over = pastLogged.count { goalKcal > 0 && it.n.kcal > goalKcal * 1.1 }

        var streak = 0
        var d = if ((daily[today]?.entries ?: 0) > 0) today else today.minusDays(1)
        while ((daily[d]?.entries ?: 0) > 0) { streak++; d = d.minusDays(1) }

        val balance = week.filter { it.date.isBefore(today) && it.entries > 0 }.sumOf { it.n.kcal - goalKcal }

        val since30 = today.minusDays(29).startMillis()
        val top = entries.asSequence()
            .filter { EntryKind.countsAsEaten(it.kind) && it.timestamp >= since30 }
            .groupBy { it.productId }
            .mapNotNull { (id, list) -> products[id]?.let { p -> p to list.sumOf { p.forGrams(it.grams).kcal } } }
            .sortedByDescending { it.second }
            .take(5)

        val given = entries.filter { it.kind == EntryKind.GIVEN }.sumOf { e -> products[e.productId]?.forGrams(e.grams)?.kcal ?: 0.0 }
        val total = allLogged.sumOf { it.n.kcal }

        val w = week.fold(Nutrients.ZERO) { a, x -> a + x.n }
        val pk = w.protein * 4; val fk = w.fat * 9; val ck = w.carbs * 4
        val sum = pk + fk + ck
        val split = if (sum > 0) Triple(pk / sum * 100, fk / sum * 100, ck / sum * 100) else Triple(0.0, 0.0, 0.0)

        return StatsSummary(
            week = week, month = month,
            avg7 = avg(week), avg30 = avg(month), avgAll = avg(allLogged),
            loggedDays = allLogged.size, daysInGoal = inGoal, daysOver = over, streak = streak,
            weekBalanceKcal = balance, maxDay = allLogged.maxByOrNull { it.n.kcal },
            topProducts = top, givenAwayKcal = given, totalKcal = total, macroSplit7 = split,
        )
    }
}
