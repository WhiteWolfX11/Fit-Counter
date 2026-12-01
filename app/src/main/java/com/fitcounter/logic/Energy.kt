package com.fitcounter.logic

import com.fitcounter.data.Goals
import com.fitcounter.data.WeightEntry
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** Ile kcal to 1 kg masy ciała (przybliżenie). */
const val KCAL_PER_KG = 7700.0

object Energy {
    /** Podstawowa przemiana materii (Mifflin-St Jeor). */
    fun bmr(g: Goals, weightKg: Double) = 10 * weightKg + 6.25 * g.heightCm - 5 * g.age + if (g.male) 5 else -161

    /** Całkowite zapotrzebowanie z wzoru. */
    fun tdeeFormula(g: Goals, weightKg: Double) = bmr(g, weightKg) * g.activity

    /** Kalorie potrzebne do zmiany masy o weeklyKg na tydzień. */
    fun kcalForPace(tdee: Double, weeklyKg: Double) = tdee + weeklyKg * KCAL_PER_KG / 7

    /** Szacowane tempo (kg/tydz.) przy danej podaży kalorii. */
    fun paceForKcal(tdee: Double, kcal: Double) = (kcal - tdee) * 7 / KCAL_PER_KG

    /** Makro dla danej kaloryczności: białko g/kg, tłuszcz 27% energii, reszta węglowodany. */
    fun macrosFor(kcal: Double, weightKg: Double, cutting: Boolean): Triple<Double, Double, Double> {
        val p = weightKg * if (cutting) 2.0 else 1.8
        val f = kcal * 0.27 / 9
        val c = ((kcal - p * 4 - f * 9) / 4).coerceAtLeast(0.0)
        return Triple(p, f, c)
    }

    data class WeightTrend(val currentKg: Double, val kgPerWeek: Double, val days: Int)

    /** Trend masy (regresja liniowa) z ostatnich `days` dni. Null, gdy za mało pomiarów. */
    fun trend(weights: List<WeightEntry>, days: Int = 28, now: Long = System.currentTimeMillis()): WeightTrend? {
        val from = now - days * 86_400_000L
        val pts = weights.filter { it.timestamp >= from }
        if (pts.size < 2) return null
        val span = (pts.last().timestamp - pts.first().timestamp) / 86_400_000.0
        if (span < 6) return null
        val xs = pts.map { (it.timestamp - from) / 86_400_000.0 }
        val ys = pts.map { it.kg }
        val mx = xs.average(); val my = ys.average()
        val sxx = xs.sumOf { (it - mx) * (it - mx) }
        if (sxx <= 0) return null
        val slope = xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / sxx
        val nowX = (now - from) / 86_400_000.0
        return WeightTrend(my + slope * (nowX - mx), slope * 7, span.roundToInt())
    }

    data class TuneResult(
        val observedTdee: Double,
        val newKcal: Double,
        val oldKcal: Double,
        val trend: WeightTrend,
        val avgIntake: Double,
        val loggedDays: Int,
    )

    /**
     * Automatyczne dostrajanie: z rzeczywistej zmiany wagi i średniego jedzenia wylicza faktyczne
     * zapotrzebowanie (uwzględnia nieznaną aktywność) i koryguje cel kalorii pod zaplanowane tempo.
     * Zmiana maks. ±150 kcal na raz, żeby szum pomiarów nie szarpał celem.
     */
    fun autoTune(g: Goals, weights: List<WeightEntry>, daily: Map<LocalDate, DayTotal>, today: LocalDate = LocalDate.now()): TuneResult? {
        val now = today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val trend = trend(weights, now = now) ?: return null
        val window = (1..trend.days).map { today.minusDays(it.toLong()) }
        val logged = window.mapNotNull { daily[it] }.filter { it.entries > 0 && it.n.kcal > 500 }
        if (logged.size < trend.days * 0.6 || logged.size < 7) return null
        val avgIntake = logged.map { it.n.kcal }.average()
        val observed = avgIntake - trend.kgPerWeek * KCAL_PER_KG / 7
        val target = kcalForPace(observed, g.weeklyChangeKg)
        val delta = (target - g.kcal).coerceIn(-150.0, 150.0)
        if (abs(delta) < 25) return TuneResult(observed, g.kcal, g.kcal, trend, avgIntake, logged.size)
        val newKcal = (((g.kcal + delta) / 10).roundToInt() * 10.0).coerceAtLeast(if (g.male) 1500.0 else 1200.0)
        return TuneResult(observed, newKcal, g.kcal, trend, avgIntake, logged.size)
    }
}
