package com.fitcounter.logic

import com.fitcounter.data.Product
import java.text.Normalizer
import kotlin.math.roundToInt

/** Ocena produktu: Nutri-Score z wartości odżywczych + analiza składu (dodatki, przetworzenie). */
data class ProductRating(
    val score: Int,                 // 0..100
    val label: String,
    val nutriGrade: Char,           // A..E
    val pros: List<String>,
    val cons: List<String>,
    val additives: List<String>,
    val ingredientCount: Int?,
)

object ProductScore {

    /** Dodatki z dyskusyjną opinią (konserwanty azotynowe, słodziki, wzmacniacze, barwniki azowe itp.). */
    private val riskyAdditives = mapOf(
        "e102" to "tartrazyna (barwnik)", "e104" to "żółcień chinolinowa (barwnik)", "e110" to "żółcień pomarańczowa (barwnik)",
        "e120" to "koszenila (barwnik)", "e122" to "azorubina (barwnik)", "e124" to "czerwień koszenilowa (barwnik)", "e129" to "czerwień Allura (barwnik)",
        "e131" to "błękit patentowy (barwnik)", "e133" to "błękit brylantowy (barwnik)", "e150c" to "karmel amoniakalny", "e150d" to "karmel siarczynowo-amoniakalny",
        "e171" to "dwutlenek tytanu", "e211" to "benzoesan sodu (konserwant)", "e220" to "dwutlenek siarki", "e223" to "pirosiarczyn sodu",
        "e249" to "azotyn potasu", "e250" to "azotyn sodu (peklowanie)", "e251" to "azotan sodu", "e252" to "azotan potasu",
        "e320" to "BHA (przeciwutleniacz)", "e321" to "BHT (przeciwutleniacz)", "e338" to "kwas fosforowy", "e339" to "fosforany sodu",
        "e340" to "fosforany potasu", "e341" to "fosforany wapnia", "e450" to "difosforany", "e451" to "trifosforany", "e452" to "polifosforany",
        "e407" to "karagen", "e433" to "polisorbat 80", "e466" to "karboksymetyloceluloza", "e471" to "mono- i diglicerydy kw. tłuszczowych",
        "e621" to "glutaminian sodu", "e627" to "guanylan disodowy", "e631" to "inozynian disodowy", "e635" to "rybonukleotydy",
        "e950" to "acesulfam K (słodzik)", "e951" to "aspartam (słodzik)", "e952" to "cyklaminiany (słodzik)", "e954" to "sacharyna (słodzik)",
        "e955" to "sukraloza (słodzik)", "e962" to "sól aspartam-acesulfam",
    )

    private val ultraMarkers = listOf(
        "syrop glukozowo", "syrop fruktozowy", "syrop glukozowy", "izoglukoz", "maltodekstryn", "skrobia modyfikowana", "hydrolizat", "białko hydrolizowane",
        "aromat", "wzmacniacz smaku", "emulgator", "substancja słodząca", "słodzik", "barwnik", "utwardzon", "tłuszcz roślinny utwardzony",
        "dekstroza", "inwert", "glukoza-fruktoza",
    ).map(::norm)

    private fun norm(s: String) = Normalizer.normalize(s.lowercase().replace('ł', 'l'), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    // ---------------------------------------------------------------- Nutri-Score (żywność ogólna)

    private fun points(v: Double, thresholds: DoubleArray): Int = thresholds.count { v > it }

    fun nutriScorePoints(p: Product): Int {
        val kj = p.kcal * 4.184
        val n = points(kj, doubleArrayOf(335.0, 670.0, 1005.0, 1340.0, 1675.0, 2010.0, 2345.0, 2680.0, 3015.0, 3350.0)) +
            points(p.sugars, doubleArrayOf(4.5, 9.0, 13.5, 18.0, 22.5, 27.0, 31.0, 36.0, 40.0, 45.0)) +
            points(p.saturatedFat, doubleArrayOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0)) +
            points(p.salt * 400, doubleArrayOf(90.0, 180.0, 270.0, 360.0, 450.0, 540.0, 630.0, 720.0, 810.0, 900.0))
        val fiber = points(p.fiber, doubleArrayOf(0.9, 1.9, 2.8, 3.7, 4.7))
        val protein = points(p.protein, doubleArrayOf(1.6, 3.2, 4.8, 6.4, 8.0))
        return if (n >= 11) n - fiber else n - fiber - protein
    }

    fun nutriGrade(points: Int): Char = when {
        points <= -1 -> 'A'
        points <= 2 -> 'B'
        points <= 10 -> 'C'
        points <= 18 -> 'D'
        else -> 'E'
    }

    // ---------------------------------------------------------------- Skład

    /** Wycina listę składników z tekstu OCR (od "Składniki:" do sekcji wartości odżywczych / przechowywania). */
    fun extractIngredients(ocr: String): String {
        val flat = ocr.replace('\n', ' ').replace(Regex("\\s+"), " ").trim()
        val n = norm(flat)
        val start = Regex("(sklad(niki)?|ingredients|zutaten)\\s*:?").find(n)?.range?.last?.plus(1) ?: 0
        val endRe = Regex("(wartosc odzywcza|wartosci odzywcze|przechowywac|nalezy spozyc|najlepiej spozyc|moze zawierac|producent|nutrition|masa netto)")
        val end = endRe.find(n, start)?.range?.first ?: flat.length
        return flat.substring(start.coerceAtMost(flat.length), end.coerceIn(start, flat.length)).trim().trim(':', ' ', '.')
    }

    private fun splitIngredients(text: String): List<String> {
        // przecinki poza nawiasami
        val out = mutableListOf<String>()
        var depth = 0
        val cur = StringBuilder()
        for (ch in text) {
            when (ch) {
                '(', '[' -> { depth++; cur.append(ch) }
                ')', ']' -> { depth--; cur.append(ch) }
                ',', ';' -> if (depth <= 0) { out += cur.toString().trim(); cur.clear() } else cur.append(ch)
                else -> cur.append(ch)
            }
        }
        if (cur.isNotBlank()) out += cur.toString().trim()
        return out.filter { it.isNotBlank() }
    }

    fun rate(p: Product, ingredients: String?): ProductRating {
        val pros = mutableListOf<String>()
        val cons = mutableListOf<String>()
        val pts = nutriScorePoints(p)
        val grade = nutriGrade(pts)
        var score = when (grade) { 'A' -> 88.0; 'B' -> 74.0; 'C' -> 56.0; 'D' -> 36.0; else -> 18.0 }

        if (p.protein >= 15) pros += "Dużo białka (${p.protein.fmt(1)} g/100 g)" else if (p.protein >= 8) pros += "Sporo białka"
        if (p.fiber >= 6) pros += "Dużo błonnika (${p.fiber.fmt(1)} g/100 g)" else if (p.fiber >= 3) pros += "Źródło błonnika"
        if (p.sugars >= 22.5) cons += "Dużo cukru (${p.sugars.fmt(1)} g/100 g)" else if (p.sugars <= 5 && p.carbs > 10) pros += "Mało cukru"
        if (p.saturatedFat >= 5) cons += "Dużo tłuszczów nasyconych (${p.saturatedFat.fmt(1)} g/100 g)"
        if (p.salt >= 1.5) cons += "Dużo soli (${p.salt.fmt(2)} g/100 g)" else if (p.salt in 0.0..0.3 && p.kcal > 0) pros += "Mało soli"
        if (p.kcal >= 450) cons += "Bardzo kaloryczny (${p.kcal.fmt()} kcal/100 g)"
        if (p.kcal > 0 && p.protein * 4 / p.kcal >= 0.3) pros += "Wysoka gęstość białka (${(p.protein * 4 / p.kcal * 100).fmt()}% energii)"

        val additives = mutableListOf<String>()
        var count: Int? = null
        if (!ingredients.isNullOrBlank()) {
            val n = norm(ingredients)
            val list = splitIngredients(ingredients)
            count = list.size
            Regex("e\\s?-?(\\d{3,4}[a-z]?)").findAll(n).map { "e" + it.groupValues[1] }.distinct().forEach { code ->
                riskyAdditives[code]?.let { additives += "${code.uppercase()} – $it" }
            }
            val ultra = ultraMarkers.filter { n.contains(it) }.distinct()
            val firstThree = list.take(3).map(::norm)
            if (firstThree.any { it.contains("cukier") || it.contains("syrop") || it.contains("glukoz") }) {
                cons += "Cukier wśród 3 pierwszych składników"; score -= 8
            }
            if (n.contains("palmow")) { cons += "Olej/tłuszcz palmowy"; score -= 5 }
            if (n.contains("utwardzon") && !n.contains("nieutwardzon")) { cons += "Tłuszcz utwardzony (izomery trans)"; score -= 12 }
            if (additives.isNotEmpty()) { cons += "Dyskusyjne dodatki: ${additives.size}"; score -= (additives.size * 7).coerceAtMost(28) }
            if (ultra.size >= 2) { cons += "Produkt wysoko przetworzony (${ultra.take(3).joinToString(", ")})"; score -= 10 }
            if (list.size <= 5 && additives.isEmpty() && ultra.isEmpty()) { pros += "Krótki, prosty skład (${list.size} skł.)"; score += 10 }
            else if (list.size >= 15) { cons += "Długi skład (${list.size} składników)"; score -= 4 }
        }
        val s = score.roundToInt().coerceIn(0, 100)
        val label = when {
            s >= 75 -> "Świetny wybór"
            s >= 55 -> "Dobry"
            s >= 35 -> "Średnio – z umiarem"
            else -> "Jedz okazjonalnie"
        }
        return ProductRating(s, label, grade, pros.distinct(), cons.distinct(), additives, count)
    }
}
