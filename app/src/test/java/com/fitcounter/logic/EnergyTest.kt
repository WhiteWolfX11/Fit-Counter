package com.fitcounter.logic

import com.fitcounter.data.Goals
import com.fitcounter.data.WeightEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class EnergyTest {
    private val day = 86_400_000L

    @Test
    fun trendDetectsLoss() {
        val now = 100 * day
        val w = (0..20).map { WeightEntry(timestamp = now - (20 - it) * day, kg = 85.0 - it * 0.07) }
        val t = Energy.trend(w, now = now)
        assertNotNull(t)
        assertEquals(-0.49, t!!.kgPerWeek, 0.02)
    }

    @Test
    fun autoTuneLowersKcalWhenLosingTooSlow() {
        val today = LocalDate.of(2026, 12, 1)
        val now = today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        // waga stoi w miejscu przy 2400 kcal → realne TDEE ≈ 2400; plan −0.5 kg/tydz → cel powinien spaść (max −150)
        val w = (0..21).map { WeightEntry(timestamp = now - (21 - it) * day, kg = 80.0 + (it % 2) * 0.1) }
        val daily = (1..21).associate { val d = today.minusDays(it.toLong()); d to DayTotal(d, Nutrients(kcal = 2400.0), 5) }
        val g = Goals(kcal = 2400.0, weeklyChangeKg = -0.5)
        val r = Energy.autoTune(g, w, daily, today)
        assertNotNull(r)
        assertEquals(2250.0, r!!.newKcal, 0.1)
        assertTrue(r.observedTdee in 2300.0..2500.0)
    }

    @Test
    fun paceRoundTrip() {
        val k = Energy.kcalForPace(2500.0, -0.5)
        assertEquals(-0.5, Energy.paceForKcal(2500.0, k), 1e-9)
    }
}
