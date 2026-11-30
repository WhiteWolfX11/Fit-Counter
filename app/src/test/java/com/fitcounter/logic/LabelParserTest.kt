package com.fitcounter.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LabelParserTest {

    @Test
    fun parsesPolishTableInOneLinePerRow() {
        val text = """
            Wartość odżywcza w 100 g
            Wartość energetyczna 1550 kJ / 370 kcal
            Tłuszcz 7,0 g
            w tym kwasy tłuszczowe nasycone 1,2 g
            Węglowodany 58,7 g
            w tym cukry 1,1 g
            Błonnik 10 g
            Białko 13,5 g
            Sól 0,01 g
            Masa netto: 500 g
        """.trimIndent()
        val r = LabelParser.parseText(text)
        assertEquals(370.0, r.kcal!!, 0.01)
        assertEquals(7.0, r.fat!!, 0.01)
        assertEquals(1.2, r.saturatedFat!!, 0.01)
        assertEquals(58.7, r.carbs!!, 0.01)
        assertEquals(1.1, r.sugars!!, 0.01)
        assertEquals(10.0, r.fiber!!, 0.01)
        assertEquals(13.5, r.protein!!, 0.01)
        assertEquals(0.01, r.salt!!, 0.001)
        assertEquals(500.0, r.packageWeight!!, 0.01)
    }

    @Test
    fun parsesColumnsDetectedAsSeparateLines() {
        // Typowy wynik OCR: nazwy w lewej kolumnie, wartości 100 g i porcji jako osobne linie po prawej.
        fun l(t: String, x: Int, y: Int) = OcrLine(t, x, y, x + 120, y + 20)
        val lines = listOf(
            l("Wartość energetyczna", 0, 0), l("1550 kJ", 300, 0), l("465 kJ", 450, 0),
            l("370 kcal", 300, 24), l("111 kcal", 450, 24),
            l("Tłuszcz", 0, 50), l("7 g", 300, 50), l("2,1 g", 450, 50),
            l("- w tym kwasy tłuszczowe nasycone", 0, 75), l("1,2 g", 300, 76), l("0,4 g", 450, 76),
            l("Węglowodany", 0, 100), l("58,7 g", 300, 101), l("17,6 g", 450, 101),
            l("- w tym cukry", 0, 125), l("1,1 g", 300, 125), l("0,3 g", 450, 125),
            l("Białko", 0, 150), l("13,5 g", 300, 150), l("4,1 g", 450, 150),
            l("Sól", 0, 175), l("<0,01 g", 300, 175), l("0 g", 450, 175),
        )
        val r = LabelParser.parse(lines)
        assertEquals(370.0, r.kcal!!, 0.01)
        assertEquals(7.0, r.fat!!, 0.01)
        assertEquals(1.2, r.saturatedFat!!, 0.01)
        assertEquals(58.7, r.carbs!!, 0.01)
        assertEquals(1.1, r.sugars!!, 0.01)
        assertEquals(13.5, r.protein!!, 0.01)
        assertEquals(0.01, r.salt!!, 0.001)
    }

    @Test
    fun fallsBackToKilojoules() {
        val r = LabelParser.parseText("Energia 1000 kJ\nBiałko 10 g")
        assertNotNull(r.kcal)
        assertEquals(239.0, r.kcal!!, 1.0)
    }

    @Test
    fun englishLabel() {
        val r = LabelParser.parseText("Energy 2100kJ/502kcal\nFat 25g\nof which saturates 10g\nCarbohydrate 60g\nof which sugars 30g\nProtein 6g\nSalt 0.5g")
        assertEquals(502.0, r.kcal!!, 0.01)
        assertEquals(25.0, r.fat!!, 0.01)
        assertEquals(10.0, r.saturatedFat!!, 0.01)
        assertEquals(30.0, r.sugars!!, 0.01)
        assertEquals(0.5, r.salt!!, 0.01)
    }
}
