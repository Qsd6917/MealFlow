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
                FoodRefEntry(n = "鸡蛋（白皮）", b = "鸡蛋", k = 138.0, p = 12.7, f = 9.0, ch = 1.5),
                FoodRefEntry(n = "鸡胸脯肉", b = "鸡胸脯肉", k = 118.0, p = 24.6, f = 1.9, ch = 0.0)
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

    @Test
    fun aliasDictionaryMatchesChickenBreast() {
        val chicken = FoodReferenceDb.findExactOrBest("鸡胸肉")
        assertNotNull(chicken)
        assertEquals("鸡胸脯肉", chicken!!.name)
        assertEquals(118.0, chicken.energyKcal100, 0.01)

        val searchRes = FoodReferenceDb.search("鸡胸肉")
        assertTrue(searchRes.any { it.name == "鸡胸脯肉" })
    }

    @Test
    fun detectsHighVarianceFreshVsDryCandidates() {
        val candidates = FoodReferenceDb.findAmbiguityCandidates("香菇")
        assertTrue(candidates.size >= 2)
        assertTrue(candidates.any { it.energyKcal100 == 26.0 })
        assertTrue(candidates.any { it.energyKcal100 == 274.0 })

        assertTrue(FoodReferenceDb.findAmbiguityCandidates("鸡蛋").isEmpty())
    }

    @Test
    fun resolveFoodFollowsUnifiedPriority() {
        // Without personal library: FoodReferenceDb (26 kcal) beats pantry (34 kcal)
        val (refMeal, refSource) = IngredientParser.resolveFood("香菇", emptyList())
        assertNotNull(refMeal)
        assertEquals(26.0, refMeal!!.energyKcal100, 0.01)
        assertEquals("参考食物库", refSource)

        // With personal library: personal library beats FoodReferenceDb
        val personal = com.example.nutritracker.data.entity.Meal(name = "香菇", energyKcal100 = 50.0)
        val (personalMeal, personalSource) = IngredientParser.resolveFood("香菇", listOf(personal))
        assertEquals(50.0, personalMeal!!.energyKcal100, 0.01)
        assertEquals("个人食物库", personalSource)

        // Missing from reference DB: falls back to pantry
        val (fallbackMeal, fallbackSource) = IngredientParser.resolveFood("白玉菇", emptyList())
        assertNotNull(fallbackMeal)
        assertEquals(27.0, fallbackMeal!!.energyKcal100, 0.01)
        assertEquals("离线兜底", fallbackSource)

        // High variance note surfaced on parsed draft
        val parsed = IngredientParser.parse("香菇100g")
        assertEquals(1, parsed.size)
        assertTrue(parsed[0].note.contains("参考食物库"))
        assertTrue(parsed[0].note.contains("注意鲜/干差异"))
    }

    @Test
    fun pinyinAndInitialsMatchCommonFoods() {
        val byInitials = FoodReferenceDb.search("jxr")
        assertTrue(byInitials.any { it.name == "鸡胸脯肉" })

        val byFullPinyin = FoodReferenceDb.search("xihongshi")
        assertTrue(byFullPinyin.any { it.name.contains("番茄") })

        val byMushroom = FoodReferenceDb.findExactOrBest("xg")
        assertNotNull(byMushroom)
        assertEquals(26.0, byMushroom!!.energyKcal100, 0.01)
    }

    @Test
    fun commonPortionUnitsConvertToReferenceGrams() {
        val parsed = IngredientParser.parse("香蕉一根 米饭一碗 苹果一个 全麦面包两片 内酯豆腐一盒")
        assertEquals(5, parsed.size)
        assertEquals("100", parsed[0].grams)
        assertTrue(parsed[0].note.contains("按每根约 100 g"))
        assertEquals("150", parsed[1].grams)
        assertTrue(parsed[1].note.contains("按每碗约 150 g"))
        assertEquals("180", parsed[2].grams)
        assertEquals("70", parsed[3].grams)
        assertEquals("300", parsed[4].grams)
    }

    @Test
    fun resolveFoodPrefersFavoritePersonalEntry() {
        val normal = com.example.nutritracker.data.entity.Meal(name = "香菇", energyKcal100 = 30.0, isFavorite = false)
        val fav = com.example.nutritracker.data.entity.Meal(name = "香菇", energyKcal100 = 42.0, isFavorite = true)
        val (picked, source) = IngredientParser.resolveFood("香菇", listOf(normal, fav))
        assertEquals(42.0, picked!!.energyKcal100, 0.01)
        assertEquals("个人食物库", source)
    }

    @Test
    fun categoriesAndBrowseByCategoryWork() {
        FoodReferenceDb.setForTest(
            listOf(
                FoodRefEntry(n = "香菇（鲜）", c = "菌菇", k = 26.0),
                FoodRefEntry(n = "白玉菇", c = "菌菇", k = 27.0),
                FoodRefEntry(n = "鸡胸脯肉", c = "肉类", k = 118.0)
            )
        )
        val cats = FoodReferenceDb.categories()
        assertEquals("菌菇" to 2, cats[0])
        assertEquals("肉类" to 1, cats[1])

        assertEquals(2, FoodReferenceDb.browseByCategory("菌菇", "").size)
        assertEquals(1, FoodReferenceDb.browseByCategory("肉类", "jxr").size)
        assertTrue(FoodReferenceDb.browseByCategory("菌菇", "jxr").isEmpty())
    }
}
