package com.example.nutritracker.feature.meal

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class FoodReferenceDbTest {
    @Before
    fun setup() {
        FoodReferenceDb.setForTest(
            listOf(
                FoodRefEntry(n = "香菇（干）［香蕈，冬菇］", b = "香菇", a = listOf("香蕈", "冬菇"), k = 274.0, p = 20.0, f = 1.2, ch = 59.0),
                FoodRefEntry(n = "香菇（鲜）［香蕈，冬菇］", b = "香菇", a = listOf("香蕈", "冬菇"), k = 26.0, p = 2.2, f = 0.5, ch = 5.2),
                FoodRefEntry(n = "番茄［西红柿］", b = "番茄", a = listOf("西红柿"), k = 15.0, p = 0.9, f = 0.2, ch = 3.3),
                FoodRefEntry(n = "鸡蛋（代表值）", b = "鸡蛋", k = 139.0, p = 13.1, f = 8.6, ch = 2.4),
                FoodRefEntry(n = "鸡蛋（白皮）", b = "鸡蛋", k = 138.0, p = 12.7, f = 9.0, ch = 1.5)
            )
        )
    }

    @Test
    fun prefersRepresentativeAndFreshEntries() {
        val egg = FoodReferenceDb.findExactOrBest("鸡蛋")
        assertNotNull(egg)
        assertEquals(139.0, egg!!.energyKcal100, 0.01)

        val mushroom = FoodReferenceDb.findExactOrBest("香菇")
        assertNotNull(mushroom)
        assertEquals(26.0, mushroom!!.energyKcal100, 0.01)
    }

    @Test
    fun matchesAlias() {
        val tomato = FoodReferenceDb.findExactOrBest("西红柿")
        assertNotNull(tomato)
        assertEquals("番茄［西红柿］", tomato!!.name)
        assertEquals(15.0, tomato.energyKcal100, 0.01)
    }

    @Test
    fun searchRanksExactAndAliasFirst() {
        val res = FoodReferenceDb.search("冬菇")
        assertEquals(2, res.size)
        assertTrue(res.any { it.name.contains("香菇（鲜）") })
    }

    @Test
    fun parsesCsvAndSanotsuJson() {
        val csv = """
            name,kcal,protein,fat,carbs
            鸡胸肉,133,19.4,5.0,2.5
            脱脂牛奶,36,3.4,0.2,5.0
        """.trimIndent()
        val csvItems = FoodReferenceDb.parseImportText(csv)
        assertEquals(2, csvItems.size)
        assertEquals("鸡胸肉", csvItems[0].n)
        assertEquals(133.0, csvItems[0].k, 0.01)

        val json = """[{"foodName":"豆腐（南）","energyKCal":"57","protein":"6.2","fat":"2.5","CHO":"2.4"}]"""
        val jsonItems = FoodReferenceDb.parseImportText(json)
        assertEquals(1, jsonItems.size)
        assertEquals("豆腐（南）", jsonItems[0].n)
        assertEquals(57.0, jsonItems[0].k, 0.01)
    }
}
