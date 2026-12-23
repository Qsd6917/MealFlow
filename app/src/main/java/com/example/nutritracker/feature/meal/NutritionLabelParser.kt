package com.example.nutritracker.feature.meal

import com.example.nutritracker.data.entity.Meal
import com.example.nutritracker.data.entity.MealSource
import com.example.nutritracker.util.UnitCalc
import java.text.Normalizer

object NutritionLabelParser {
    private const val NUM = """(\d+(?:\.\d+)?)"""

    private val energyRegex = Regex("""(?:能量|热量|energy)\s*[:：]?\s*$NUM\s*(千焦|kj|千卡|大卡|kcal)""", RegexOption.IGNORE_CASE)
    private val proteinRegex = Regex("""(?:蛋白质|蛋白|protein)\s*[:：]?\s*$NUM\s*(克|g)?""", RegexOption.IGNORE_CASE)
    private val fatRegex = Regex("""(?<!饱和)(?:脂肪|fat)\s*[:：]?\s*$NUM\s*(克|g)?""", RegexOption.IGNORE_CASE)
    private val satFatRegex = Regex("""(?:饱和脂肪|饱和脂肪酸|\bsaturated\s*fat)\s*[:：]?\s*$NUM\s*(克|g)?""", RegexOption.IGNORE_CASE)
    private val carbsRegex = Regex("""(?:碳水化合物|碳水|carbohydrate[s]?)\s*[:：]?\s*$NUM\s*(克|g)?""", RegexOption.IGNORE_CASE)
    private val sugarRegex = Regex("""(?:糖|sugars?)\s*[:：]?\s*$NUM\s*(克|g)?""", RegexOption.IGNORE_CASE)
    private val fiberRegex = Regex("""(?:膳食纤维|纤维|fiber)\s*[:：]?\s*$NUM\s*(克|g)?""", RegexOption.IGNORE_CASE)
    private val sodiumRegex = Regex("""(?:钠|sodium)\s*[:：]?\s*$NUM\s*(毫克|mg|克|g)?""", RegexOption.IGNORE_CASE)

    private val basis = Regex("""(?:每\s*(?:一?份)?|per\s+(?:serving)?|serving\s+size)\s*:?\s*\(?\s*$NUM\s*(?:克|g(?![a-z]))""", RegexOption.IGNORE_CASE)
    private val serving = Regex("""每\s*一?份|per\s+serving|serving\s+size""", RegexOption.IGNORE_CASE)
    private val otherFat = Regex("""(?:\b(?:saturated|unsaturated|trans|polyunsaturated|monounsaturated)\s+fat\b|(?:饱和|反式)\s*脂肪)""", RegexOption.IGNORE_CASE)

    fun parse(text: String, defaultName: String = ""): Meal? {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
            .replace("\u3000", " ")
            .trim()
        if (normalized.isEmpty()) return null

        val weights = basis.findAll(normalized).map { it.groupValues[1].toDouble() }.distinct().toList()
        if (weights.size > 1 || (weights.isEmpty() && serving.containsMatchIn(normalized))) return null
        if (Regex("""(?:每|per)\s*[\d.]+\s*(?:毫升|ml)""", RegexOption.IGNORE_CASE).containsMatchIn(normalized)) return null
        val grams = weights.singleOrNull() ?: 100.0
        if (!grams.isFinite() || grams <= 0.0) return null
        val scale = 100.0 / grams
        val energyMatch = energyRegex.find(normalized)
        val protein = proteinRegex.find(normalized)?.groupValues?.get(1)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val fat = fatRegex.find(otherFat.replace(normalized, " "))?.groupValues?.get(1)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val carbs = carbsRegex.find(normalized)?.groupValues?.get(1)?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val satFat = satFatRegex.find(normalized)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it >= 0.0 }
        val sugar = sugarRegex.find(normalized)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it >= 0.0 }
        val fiber = fiberRegex.find(normalized)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it >= 0.0 }
        val sodiumMg = sodiumRegex.find(normalized)?.let { m ->
            val v = m.groupValues[1].toDoubleOrNull()?.takeIf { it >= 0.0 } ?: return@let null
            val unit = m.groupValues[2].lowercase()
            if (unit == "g" || unit == "克") v * 1000.0 else v
        }

        val kcal = if (energyMatch != null) {
            val raw = energyMatch.groupValues[1].toDoubleOrNull() ?: return null
            val unit = energyMatch.groupValues[2].lowercase()
            if (unit == "kj" || unit == "千焦") UnitCalc.kjToKcal(raw) else raw
        } else {
            if (protein == 0.0 && fat == 0.0 && carbs == 0.0) return null
            protein * 4.0 + carbs * 4.0 + fat * 9.0
        }

        val guessedName = defaultName.trim().ifEmpty {
            normalized.lines()
                .map { it.trim() }
                .firstOrNull { line ->
                    line.isNotEmpty() &&
                        !basis.containsMatchIn(line) && !serving.containsMatchIn(line) &&
                        !line.contains("营养成分") &&
                        !line.contains("项目") &&
                        !line.contains("NRV", ignoreCase = true) &&
                        !energyRegex.containsMatchIn(line) &&
                        !proteinRegex.containsMatchIn(line) &&
                        !fatRegex.containsMatchIn(line) &&
                        !carbsRegex.containsMatchIn(line) &&
                        !sodiumRegex.containsMatchIn(line)
                }
                ?.take(24)
                .orEmpty()
                .ifEmpty { "包装食品" }
        }

        if (listOfNotNull(kcal, protein, carbs, fat, satFat, sugar, fiber, sodiumMg)
                .any { !(it * scale).isFinite() }) return null
        return Meal(
            name = guessedName,
            source = MealSource.MANUAL,
            energyKcal100 = (Math.round(kcal * scale * 10.0) / 10.0),
            proteins100 = protein * scale,
            fat100 = fat * scale,
            carbohydrates100 = carbs * scale,
            saturatedFat100 = satFat?.times(scale),
            sugars100 = sugar?.times(scale),
            fiber100 = fiber?.times(scale),
            sodium100 = sodiumMg?.times(scale)
        )
    }
}
