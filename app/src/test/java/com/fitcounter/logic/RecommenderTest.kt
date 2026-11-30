package com.fitcounter.logic

import com.fitcounter.data.Product
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommenderTest {
    @Test
    fun picksProteinFoodWhenProteinMissing() {
        val chicken = Product(id = 1, name = "Kurczak", kcal = 100.0, protein = 22.0, fat = 1.5, carbs = 0.0, packageWeight = 500.0)
        val candy = Product(id = 2, name = "Cukierki", kcal = 400.0, protein = 0.0, fat = 0.0, carbs = 100.0, packageWeight = 200.0)
        val rice = Product(id = 3, name = "Ryż", kcal = 350.0, protein = 7.0, fat = 1.0, carbs = 77.0, packageWeight = 1000.0)
        val goal = Nutrients(kcal = 2000.0, protein = 150.0, fat = 60.0, carbs = 220.0)
        val remaining = Nutrients(kcal = 450.0, protein = 60.0, fat = 5.0, carbs = 40.0)
        val s = Recommender.suggest(remaining, goal, listOf(chicken, candy, rice).map { Candidate(it, 400.0, false) })
        assertTrue(s.isNotEmpty())
        assertTrue(s.first().items.any { it.first.id == 1L })
        assertTrue(s.first().matchPercent > 70)
    }
}
