package com.example.nutritracker

import com.example.nutritracker.feature.meal.BarcodeFoodEntry
import com.example.nutritracker.feature.meal.IngredientParser
import com.example.nutritracker.feature.meal.NutritionLabelParser
import com.example.nutritracker.feature.meal.OpenFoodFactsClient
import com.example.nutritracker.feature.meal.PersonalBarcodes
import com.example.nutritracker.feature.meal.PersonalPortion
import com.example.nutritracker.feature.meal.PersonalPortions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class P2FeaturesTest {

    @Test
    fun personalPortionOverridesDefaultEstimate() {
        PersonalPortions.setForTest(
            listOf(
                PersonalPortion(foodName = "米饭", unit = "碗", amount = 165.0),
                PersonalPortion(foodName = "食用油", unit = "勺", amount = 7.0)
            )
        )
        assertEquals(165.0, IngredientParser.estimatePortionGrams("米饭", "碗")!!, 0.01)
        assertEquals(7.0, IngredientParser.estimatePortionGrams("食用油", "勺")!!, 0.01)
        // Clean up
        PersonalPortions.setForTest(emptyList())
        assertEquals(150.0, IngredientParser.estimatePortionGrams("米饭", "碗")!!, 0.01)
    }

    @Test
    fun nutritionLabelParserParsesChineseKjTable() {
        val label = """
            内酯豆腐
            营养成分表
            项目          每100克      NRV%
            能量          223千焦       3%
            蛋白质        5.0克         8%
            脂肪          2.5克         4%
            碳水化合物    2.8克         1%
            钠            25毫克        1%
        """.trimIndent()
        val meal = NutritionLabelParser.parse(label)
        assertNotNull(meal)
        assertEquals("内酯豆腐", meal!!.name)
        assertEquals(53.3, meal.energyKcal100, 0.1)
        assertEquals(5.0, meal.proteins100, 0.01)
        assertEquals(2.5, meal.fat100, 0.01)
        assertEquals(2.8, meal.carbohydrates100, 0.01)
        assertEquals(25.0, meal.sodium100!!, 0.01)
    }

    @Test
    fun nutritionLabelParserReturnsNullForEmptyText() {
        assertNull(NutritionLabelParser.parse(""))
        assertNull(NutritionLabelParser.parse("随便一段文字没有营养数据"))
    }

    @Test
    fun barcodeLookupAndCacheWork() {
        val json = """
            {
              "status": 1,
              "product": {
                "product_name": "Nutella",
                "brands": "Ferrero",
                "nutriments": {
                  "energy-kcal_100g": 539,
                  "carbohydrates_100g": 57.5,
                  "fat_100g": 30.9,
                  "proteins_100g": 6.3
                }
              }
            }
        """.trimIndent()
        val parsed = OpenFoodFactsClient.parseBarcodeResponse(json)
        assertNotNull(parsed)
        assertEquals("Ferrero · Nutella", parsed!!.name)
        assertEquals(539.0, parsed.energyKcal100, 0.01)

        assertNull(OpenFoodFactsClient.parseBarcodeResponse("""{"status": 0}"""))

        PersonalBarcodes.setForTest(listOf(BarcodeFoodEntry.fromMeal("6901234567890", parsed)))
        val cached = PersonalBarcodes.lookup("6901234567890")
        assertNotNull(cached)
        assertEquals("Ferrero · Nutella", cached!!.name)
        PersonalBarcodes.setForTest(emptyList())
    }
}
