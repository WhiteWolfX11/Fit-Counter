package com.fitcounter.logic

import java.text.Normalizer
import kotlin.math.abs

/** Linia tekstu rozpoznana przez OCR wraz z położeniem na zdjęciu. */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val cy get() = (top + bottom) / 2.0
    val height get() = (bottom - top).coerceAtLeast(1)
}

data class ParsedLabel(
    val kcal: Double? = null,
    val protein: Double? = null,
    val fat: Double? = null,
    val saturatedFat: Double? = null,
    val carbs: Double? = null,
    val sugars: Double? = null,
    val fiber: Double? = null,
    val salt: Double? = null,
    val packageWeight: Double? = null,
    val warnings: List<String> = emptyList(),
) {
    val foundCount get() = listOfNotNull(kcal, protein, fat, saturatedFat, carbs, sugars, fiber, salt).size
}

/**
 * Interpretacja tabeli wartości odżywczych z OCR.
 * Szuka słów kluczowych (PL/EN/DE), a następnie pierwszej liczby w tym samym wierszu tabeli
 * (pierwsza kolumna to zwykle wartość na 100 g).
 */
object LabelParser {

    private enum class Field { SAT_FAT, FAT, SUGARS, CARBS, FIBER, PROTEIN, SALT }

    // Kolejność ma znaczenie: bardziej szczegółowe najpierw (nasycone przed tłuszczem, cukry przed węglowodanami).
    private val patterns: List<Pair<Field, Regex>> = listOf(
        Field.SAT_FAT to Regex("nasycon|saturat|gesattigt|kwasy tluszcz"),
        Field.FAT to Regex("tluszcz|\\bfat\\b|\\bfett\\b|tluszcze"),
        Field.SUGARS to Regex("cukr|sugar|zucker"),
        Field.CARBS to Regex("weglowodan|carbohydrat|kohlenhydrat|weglow"),
        Field.FIBER to Regex("blonnik|fibre|fiber|ballaststoff"),
        Field.PROTEIN to Regex("bialk|protein|eiweis"),
        Field.SALT to Regex("\\bsol\\b|\\bsalt\\b|\\bsalz\\b"),
    )

    private val number = Regex("(?<![\\d.,])(\\d{1,4}(?:[.,]\\d{1,2})?)(?![\\d])")
    private val kcalRe = Regex("(\\d{1,4}(?:[.,]\\d{1,2})?)\\s*k\\s?cal")
    private val kjRe = Regex("(\\d{2,5}(?:[.,]\\d{1,2})?)\\s*k\\s?j")
    private val weightRe = Regex(
        "(masa netto|netto|net weight|net wt|nettogewicht|waga|zawartosc|poids net)[^\\d]{0,20}(\\d{1,5}(?:[.,]\\d{1,3})?)\\s*(kg|g|ml|l)\\b"
    )
    private val looseWeightRe = Regex("(?<![\\d.,])(\\d{2,4})\\s*(g|ml)\\s*(?:e|℮)\\b")

    fun normalize(s: String): String {
        val lower = s.lowercase().replace('ł', 'l')
        val noDiacritics = Normalizer.normalize(lower, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        // Typowe pomyłki OCR w liczbach: "O" zamiast zera, "l" zamiast jedynki obok cyfr.
        return noDiacritics
            .replace(Regex("(?<=\\d)[o](?=[\\d,.\\s]|g\\b)"), "0")
            .replace(Regex("(?<=[\\d,.])[o]"), "0")
    }

    private fun parseNum(s: String) = s.replace(',', '.').toDoubleOrNull()

    fun parse(lines: List<OcrLine>): ParsedLabel {
        if (lines.isEmpty()) return ParsedLabel(warnings = listOf("Nie rozpoznano tekstu."))
        val norm = lines.map { it to normalize(it.text) }
        val values = mutableMapOf<Field, Double>()

        for ((line, text) in norm) {
            val field = patterns.firstOrNull { it.second.containsMatchIn(text) }?.first ?: continue
            if (values.containsKey(field)) continue
            if (field == Field.FAT && Regex("nasycon|saturat|gesattigt|kwasy").containsMatchIn(text)) continue
            val v = firstValueInRow(line, text, norm, patterns.first { it.first == field }.second)
            if (v != null) values[field] = v
        }

        val kcal = findKcal(norm)
        val weight = findWeight(norm)

        val warnings = mutableListOf<String>()
        val p = values[Field.PROTEIN]
        val f = values[Field.FAT]
        val c = values[Field.CARBS]
        listOf(p, f, c, values[Field.SUGARS], values[Field.FIBER], values[Field.SAT_FAT]).forEach {
            if (it != null && it > 100) warnings += "Wartość powyżej 100 g na 100 g – sprawdź odczyt."
        }
        if (kcal != null && p != null && f != null && c != null) {
            val est = 4 * p + 4 * c + 9 * f + 2 * (values[Field.FIBER] ?: 0.0)
            if (est > 0 && abs(est - kcal) / kcal > 0.25) {
                warnings += "Kalorie (${kcal.fmt()} kcal) nie zgadzają się z makroskładnikami (~${est.fmt()} kcal). Sprawdź wartości."
            }
        }
        val sugars = values[Field.SUGARS]
        if (sugars != null && c != null && sugars > c + 0.5) warnings += "Cukry większe niż węglowodany – sprawdź odczyt."
        val sat = values[Field.SAT_FAT]
        if (sat != null && f != null && sat > f + 0.5) warnings += "Tłuszcze nasycone większe niż tłuszcz – sprawdź odczyt."

        return ParsedLabel(
            kcal = kcal,
            protein = p,
            fat = f,
            saturatedFat = values[Field.SAT_FAT],
            carbs = c,
            sugars = values[Field.SUGARS],
            fiber = values[Field.FIBER],
            salt = values[Field.SALT],
            packageWeight = weight,
            warnings = warnings.distinct(),
        )
    }

    /** Pierwsza liczba po słowie kluczowym w tej samej linii, a jeśli brak – w linii leżącej w tym samym wierszu po prawej. */
    private fun firstValueInRow(line: OcrLine, text: String, all: List<Pair<OcrLine, String>>, key: Regex): Double? {
        val keyEnd = key.find(text)?.range?.last ?: 0
        val after = text.substring((keyEnd + 1).coerceAtMost(text.length))
        number.find(after.replace(Regex("<\\s*"), ""))?.let { m -> parseNum(m.groupValues[1])?.let { return it } }

        val tol = line.height * 0.6
        val candidates = all
            .filter { (o, _) -> o !== line && abs(o.cy - line.cy) <= tol && o.left >= line.left }
            .sortedBy { it.first.left }
        for ((_, t) in candidates) {
            // Pomiń linię, która jest innym słowem kluczowym.
            if (patterns.any { it.second.containsMatchIn(t) }) continue
            val cleaned = t.replace(Regex("<\\s*"), "")
            if (kjRe.containsMatchIn(cleaned) && !kcalRe.containsMatchIn(cleaned)) continue
            number.find(cleaned)?.let { m -> parseNum(m.groupValues[1])?.let { return it } }
        }
        return null
    }

    private fun findKcal(all: List<Pair<OcrLine, String>>): Double? {
        data class Hit(val line: OcrLine, val value: Double, val isKj: Boolean)
        val hits = mutableListOf<Hit>()
        for ((line, text) in all) {
            kcalRe.findAll(text).forEach { m -> parseNum(m.groupValues[1])?.let { hits += Hit(line, it, false) } }
            kjRe.findAll(text).forEach { m -> parseNum(m.groupValues[1])?.let { hits += Hit(line, it, true) } }
        }
        val energyLine = all.firstOrNull { (_, t) -> Regex("energ|kalor|wartosc en").containsMatchIn(t) }?.first
        fun pick(list: List<Hit>): Hit? {
            if (list.isEmpty()) return null
            if (energyLine != null) {
                val near = list.filter { it.line.cy >= energyLine.top - energyLine.height && it.line.cy <= energyLine.bottom + 3 * energyLine.height }
                if (near.isNotEmpty()) return near.minWith(compareBy<Hit>({ it.line.left }, { it.line.top }))
            }
            return list.minWith(compareBy<Hit>({ it.line.top }, { it.line.left }))
        }
        pick(hits.filter { !it.isKj && it.value in 0.0..950.0 })?.let { return it.value }
        pick(hits.filter { it.isKj && it.value in 0.0..4000.0 })?.let { return Math.round(it.value / 4.184).toDouble() }
        // Ostatnia próba: liczba w wierszu "wartość energetyczna" bez jednostek.
        if (energyLine != null) {
            val text = normalize(energyLine.text)
            val nums = number.findAll(text).mapNotNull { parseNum(it.groupValues[1]) }.toList()
            if (nums.size >= 2) return nums[1] // zwykle "kJ / kcal"
        }
        return null
    }

    private fun findWeight(all: List<Pair<OcrLine, String>>): Double? {
        val joined = all.joinToString("\n") { it.second }
        weightRe.find(joined)?.let { m ->
            val v = parseNum(m.groupValues[2]) ?: return@let
            return when (m.groupValues[3]) { "kg", "l" -> v * 1000; else -> v }
        }
        looseWeightRe.find(joined)?.let { m -> return parseNum(m.groupValues[1]) }
        return null
    }

    /** Gramatura z dowolnego tekstu (np. z frontu opakowania: "500 g ℮"). */
    fun findWeightIn(lines: List<OcrLine>): Double? {
        val norm = lines.map { it to normalize(it.text) }
        findWeight(norm)?.let { return it }
        // samodzielny napis "500 g" / "1 kg" – bierzemy największy (najwyższy) taki napis
        val re = Regex("(?<![\\d.,])(\\d{1,4}(?:[.,]\\d{1,3})?)\\s*(kg|g|ml|l)\\b")
        return norm.mapNotNull { (l, t) ->
            re.find(t)?.let { m ->
                val v = parseNum(m.groupValues[1]) ?: return@let null
                val g = if (m.groupValues[2] == "kg" || m.groupValues[2] == "l") v * 1000 else v
                if (g in 5.0..10000.0) l to g else null
            }
        }.maxByOrNull { it.first.height }?.second
    }

    data class FrontGuess(val name: String?, val brand: String?, val weight: Double?)

    /**
     * Zgadywanie nazwy i marki z frontu opakowania: największy napis to zwykle nazwa,
     * krótki duży napis powyżej (logo) – marka.
     */
    fun guessFront(lines: List<OcrLine>): FrontGuess {
        val words = lines.filter { it.text.count(Char::isLetter) >= 2 && !Regex("\\d+\\s*(g|kg|ml|l)\\b", RegexOption.IGNORE_CASE).containsMatchIn(it.text) }
            .sortedByDescending { it.height }
        val top = words.take(5)
        val name = top.firstOrNull()
        val brand = top.drop(1).firstOrNull { it.text.trim().length <= 22 && it.text.trim().split(Regex("\\s+")).size <= 3 && it.top < (name?.top ?: Int.MAX_VALUE) }
            ?: top.drop(1).firstOrNull { it.text.trim().length <= 22 }
        // nazwa może składać się z 2 dużych linii obok siebie (podobna wysokość)
        val nameLines = if (name == null) emptyList() else top.filter { it !== brand && it.height >= name.height * 0.7 }.take(2).sortedBy { it.top }
        fun pretty(s: String) = s.trim().lowercase().replaceFirstChar { it.uppercase() }
        return FrontGuess(
            name = nameLines.joinToString(" ") { it.text.trim() }.takeIf { it.isNotBlank() }?.let(::pretty),
            brand = brand?.text?.trim()?.let { b -> if (b == b.uppercase() && b.length > 3) pretty(b) else b },
            weight = findWeightIn(lines),
        )
    }

    /** Wersja dla czystego tekstu (bez pozycji) – każda linia osobno. */
    fun parseText(text: String): ParsedLabel =
        parse(text.lines().filter { it.isNotBlank() }.mapIndexed { i, s -> OcrLine(s, 0, i * 20, 400, i * 20 + 16) })
}
