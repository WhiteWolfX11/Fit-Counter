package com.fitcounter.logic

import kotlin.math.roundToInt

/** Produkt, który użytkownik ma w domu (do promptu). */
data class PantryItem(val name: String, val grams: Double, val daysToExpiry: Long?, val opened: Boolean, val kcal100: Double? = null)

enum class ChefMode { COOK, SHOP }

/**
 * Buduje krótki prompt dla małego modelu (Gemma 3 1B). Mały model słabo radzi sobie z długim kontekstem,
 * więc: max ~15 produktów, najpierw te z najkrótszą datą, jasny format odpowiedzi.
 */
object ChefPrompt {
    const val MAX_ITEMS = 15

    fun pantryLines(items: List<PantryItem>): List<String> =
        items.sortedWith(compareBy<PantryItem>({ it.daysToExpiry ?: Long.MAX_VALUE }, { !it.opened }))
            .take(MAX_ITEMS)
            .map { i ->
                buildString {
                    append("- ").append(i.name).append(" (").append(i.grams.roundToInt()).append(" g")
                    i.daysToExpiry?.let { d ->
                        append(", ")
                        append(when { d < 0 -> "przeterminowane"; d == 0L -> "ważne do dziś"; d <= 3 -> "ważne jeszcze $d dni"; else -> "ważne $d dni" })
                    }
                    if (i.opened) append(", otwarte")
                    i.kcal100?.let { append(", ").append(it.roundToInt()).append(" kcal/100 g") }
                    append(")")
                }
            }

    fun build(mode: ChefMode, items: List<PantryItem>, kcalLeft: Double, proteinLeft: Double, extra: String = ""): String =
        "<start_of_turn>user\n${plain(mode, items, kcalLeft, proteinLeft, extra)}<end_of_turn>\n<start_of_turn>model\n"

    /** Prompt bez szablonu Gemmy – dla Gemini API. */
    fun plain(mode: ChefMode, items: List<PantryItem>, kcalLeft: Double, proteinLeft: Double, extra: String = ""): String {
        val pantry = pantryLines(items).joinToString("\n").ifBlank { "- (brak produktów)" }
        val goal = "Do dziennego celu zostało ok. ${kcalLeft.coerceAtLeast(0.0).roundToInt()} kcal i ${proteinLeft.coerceAtLeast(0.0).roundToInt()} g białka."
        val task = when (mode) {
            ChefMode.COOK -> """Zaproponuj 2 proste, realne posiłki, które da się przygotować głównie z tych produktów. Nie musisz używać wszystkich – łącz tylko to, co do siebie pasuje; możesz dodać podstawy typu sól, przyprawy, olej. Najpierw wykorzystaj produkty z krótką datą ważności.
Dla każdego posiłku podaj: nazwę, listę składników z gramaturą, 3–4 krótkie kroki przygotowania i szacunkowe kcal."""
            ChefMode.SHOP -> """Zaproponuj krótką listę zakupów (maks. 6 pozycji), która pozwoli zrobić z tych produktów zdrowe, sycące posiłki z dużą ilością białka.
Przy każdej pozycji napisz w jednym zdaniu, do czego się przyda."""
        }
        val user = buildString {
            append("Jesteś pomocnym asystentem kulinarnym. Odpowiadaj po polsku, krótko i konkretnie. Nie używaj formatowania Markdown (bez gwiazdek i nagłówków), tylko zwykły tekst z myślnikami. Kalorie licz realnie na podstawie gramatury.\n\n")
            append("Produkty, które mam w domu:\n").append(pantry).append("\n\n")
            append(goal).append("\n\n")
            append(task)
            if (extra.isNotBlank()) append("\nDodatkowe życzenie: ").append(extra.trim())
        }
        return user
    }
}
