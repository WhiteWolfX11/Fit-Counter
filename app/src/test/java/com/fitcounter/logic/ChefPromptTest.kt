package com.fitcounter.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChefPromptTest {
    @Test fun expiringFirstAndLimited() {
        val items = (1..20).map { PantryItem("p$it", 100.0, if (it == 20) 1 else null, false) }
        val lines = ChefPrompt.pantryLines(items)
        assertEquals(ChefPrompt.MAX_ITEMS, lines.size)
        assertTrue(lines[0].startsWith("- p20"))
        assertTrue(lines[0].contains("ważne jeszcze 1 dni"))
    }

    @Test fun usesGemmaTemplate() {
        val p = ChefPrompt.build(ChefMode.SHOP, listOf(PantryItem("Ryż", 500.0, null, true)), 800.0, 60.0)
        assertTrue(p.startsWith("<start_of_turn>user\n"))
        assertTrue(p.endsWith("<start_of_turn>model\n"))
        assertTrue(p.contains("- Ryż (500 g, otwarte)"))
        assertTrue(p.contains("800 kcal"))
    }

    @Test fun plainPromptForGeminiHasNoTemplateAndKcal() {
        val p = ChefPrompt.plain(ChefMode.COOK, listOf(PantryItem("Ryż", 500.0, null, false, 351.0)), 800.0, 60.0)
        assertTrue(!p.contains("<start_of_turn>"))
        assertTrue(p.contains("- Ryż (500 g, 351 kcal/100 g)"))
    }
}
