package com.fitcounter.logic

import com.fitcounter.data.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductScoreTest {
    @Test
    fun oatsAreGood() {
        val oats = Product(name = "Płatki", kcal = 372.0, protein = 13.5, fat = 7.0, saturatedFat = 1.2, carbs = 58.7, sugars = 1.1, fiber = 10.0, salt = 0.01)
        val r = ProductScore.rate(oats, "Płatki owsiane pełnoziarniste 100%")
        assertEquals('A', r.nutriGrade)
        assertTrue(r.score >= 75)
    }

    @Test
    fun candyBarIsBad() {
        val bar = Product(name = "Baton", kcal = 520.0, protein = 5.0, fat = 28.0, saturatedFat = 15.0, carbs = 60.0, sugars = 50.0, fiber = 1.0, salt = 0.4)
        val r = ProductScore.rate(bar, "Składniki: cukier, syrop glukozowy, tłuszcz palmowy, mleko w proszku, emulgator (lecytyny), aromat, E471. Wartość odżywcza...")
        assertEquals('E', r.nutriGrade)
        assertTrue(r.score < 35)
        assertTrue(r.additives.any { it.startsWith("E471") })
    }

    @Test
    fun extractsIngredientSection() {
        val t = ProductScore.extractIngredients("Ciastka\nSkładniki: mąka pszenna, cukier, masło (mleko).\nPrzechowywać w suchym miejscu.")
        assertEquals("mąka pszenna, cukier, masło (mleko)", t)
    }
}
