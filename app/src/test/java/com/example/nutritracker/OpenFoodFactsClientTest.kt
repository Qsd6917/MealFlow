package com.example.nutritracker

import com.example.nutritracker.feature.meal.OpenFoodFactsClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenFoodFactsClientTest {

    @Test
    fun parseSearchResponse_prefersChineseNameAndConvertsUnits() {
        val json = """
            {
              "products": [
                {
                  "product_name": "Coca-Cola",
                  "product_name_zh": "可口可乐",
                  "brands": "Coca-Cola, 可口可乐",
                  "nutriments": {
                    "energy-kcal_100g": 42,
                    "carbohydrates_100g": 10.6,
                    "fat_100g": 0,
                    "proteins_100g": 0,
                    "sugars_100g": 10.6,
                    "sodium_100g": 0.004
                  }
                },
                {
                  "product_name": "Oat Milk",
                  "brands": "Oatly",
                  "nutriments": {
                    "energy_100g": 192.464,
                    "carbohydrates_100g": 6.6,
                    "fat_100g": 1.5,
                    "proteins_100g": 1.0,
                    "salt_100g": 0.1
                  }
                },
                {
                  "product_name": "",
                  "nutriments": { "energy-kcal_100g": 100 }
                },
                {
                  "product_name": "No Energy Item",
                  "nutriments": {}
                }
              ]
            }
        """.trimIndent()

        val items = OpenFoodFactsClient.parseSearchResponse(json)
        assertEquals(2, items.size)

        val coke = items[0]
        assertEquals("Coca-Cola · 可口可乐", coke.name)
        assertEquals(42.0, coke.energyKcal100, 0.01)
        assertEquals(10.6, coke.carbohydrates100, 0.01)
        assertNotNull(coke.sodium100)
        assertEquals(4.0, coke.sodium100!!, 0.01)

        val oat = items[1]
        assertEquals("Oatly · Oat Milk", oat.name)
        assertEquals(46.0, oat.energyKcal100, 0.1)
        assertNotNull(oat.sodium100)
        assertEquals(39.34, oat.sodium100!!, 0.1)
    }

    @Test
    fun parseSearchResponse_supportsSearchALiciousHitsFormat() {
        val json = """
            {
              "hits": [
                {
                  "brands": ["xx:可口可乐"],
                  "nutriments": {
                    "energy-kj_100g": 180.0,
                    "fat_100g": 0.0,
                    "saturated-fat_100g": 0.0,
                    "carbohydrates_100g": 10.6,
                    "sugars_100g": 10.6,
                    "proteins_100g": 0.0,
                    "salt_100g": 0.03048,
                    "sodium_100g": 0.012192
                  },
                  "product_name": "可口可乐",
                  "product_name_zh": "可口可乐"
                }
              ]
            }
        """.trimIndent()

        val items = OpenFoodFactsClient.parseSearchResponse(json)
        assertEquals(1, items.size)
        assertEquals("可口可乐", items[0].name)
        assertEquals(180.0 / 4.184, items[0].energyKcal100, 0.1)
        assertEquals(10.6, items[0].carbohydrates100, 0.01)
        assertEquals(12.192, items[0].sodium100!!, 0.01)
    }

    @Test
    fun parseSearchResponse_handlesInvalidJsonGracefully() {
        assertTrue(OpenFoodFactsClient.parseSearchResponse("not json").isEmpty())
        assertTrue(OpenFoodFactsClient.parseSearchResponse("").isEmpty())
    }
}
