package com.example.nutritracker

import com.example.nutritracker.feature.meal.*
import com.example.nutritracker.data.entity.IntakeType
import com.example.nutritracker.data.entity.Meal
import org.junit.Assert.*
import org.junit.Test

class IngredientParserTest {
    @Test fun realList() {
        val rows = IngredientParser.parse(IngredientParser.example)
        assertEquals("香菇 内酯豆腐 娃娃菜 姜丝 小葱 虾仁 白玉菇 鸡蛋 盐胡椒粉 酱油醋",rows.joinToString(" "){it.name})
        assertEquals(446/4.184,rows[1].total!!,1e-6)
        assertEquals(97/4.184,rows[5].total!!,1e-6)
        assertEquals("100", rows[7].grams)
        assertEquals(listOf(3,8,9),rows.indices.filter { rows[it].total==null })
        assertTrue(rows[9].note.contains("8ml"))
    }
    @Test fun customAndPortion() {
        val rows = IngredientParser.parse("烤饼80克共150千卡，250g鸡肉每100g120kcal\n杂粮饭0.2kg",listOf(Meal(name="杂粮饭",energyKcal100=140.0)))
        assertEquals(listOf(150.0,300.0,280.0),rows.map{it.total})
    }
    @Test fun noGuess() {
        assertNull(IngredientParser.parse("未知菜30g").single().total)
        assertNull(IngredientParser.parse("鸡蛋0g").single().total)
        assertEquals(0.0,IngredientParser.parse("水100g每百克0千卡").single().total!!,0.0)
    }

    @Test fun dishAndPortion() {
        val rows=IngredientParser.parse(IngredientParser.example)
        val soup=dishSnapshot("白菜豆腐汤",rows,800.0)
        assertEquals(10,soup.parts().size)
        assertEquals(rows.sumOf { it.total ?: 0.0 }/2,soup.energyKcal100*4,1e-6)
        assertTrue(soup.parts().any { it.name.contains("未计") })
    }
    @Test fun localClock() {
        val types=(0..23).map { IntakeType.suggestForTime(java.time.LocalTime.of(it,0)) }
        assertEquals((5..9).toList(),types.indices.filter { types[it]==IntakeType.BREAKFAST })
        assertEquals((11..13).toList(),types.indices.filter { types[it]==IntakeType.LUNCH })
        assertEquals((17..20).toList(),types.indices.filter { types[it]==IntakeType.DINNER })
    }
    @Test fun liquidLabel() {
        assertEquals(125.0,IngredientParser.parse("牛奶250ml每百毫升50千卡").single().total!!,1e-6)
    }

    @Test fun chatGptRecipeFormat() {
        val input = """
            菜名：番茄炒蛋

            食材及对应热量：

            · 西红柿：约 300g（2个），热量 45 千卡（15 kcal/100g）
            · 鸡蛋：约 120g（2个），热量 167 千卡（139 kcal/100g）
            · 烹调油：约 30g，热量 270 千卡（9 kcal/g）
            · 糖：约 15g，热量 60 千卡（4 kcal/g）

            整道菜总热量：约 542 千卡（45 + 167 + 270 + 60）
        """.trimIndent()
        val parsed = IngredientParser.parseStructured(input)
        assertEquals("番茄炒蛋", parsed.dishName)
        assertTrue(parsed.isStructured)
        assertEquals(4, parsed.rows.size)
        assertEquals(listOf("西红柿", "鸡蛋", "烹调油", "糖"), parsed.rows.map { it.name })
        assertEquals(listOf("300", "120", "30", "15"), parsed.rows.map { it.grams })
        assertEquals(541.8, parsed.rows.sumOf { it.total ?: 0.0 }, 1.0)
        assertTrue(parsed.rows.all { it.dish == "番茄炒蛋" })
    }

    @Test fun explicitDishPrefixWithExample() {
        val parsed = IngredientParser.parseStructured("白菜豆腐汤：" + IngredientParser.example)
        assertEquals("白菜豆腐汤", parsed.dishName)
        assertEquals(10, parsed.rows.size)
        assertTrue(parsed.rows.all { it.dish == "白菜豆腐汤" })
        assertEquals(446 / 4.184, parsed.rows[1].total!!, 1e-6)
        assertEquals(97 / 4.184, parsed.rows[5].total!!, 1e-6)
    }

    @Test fun numberedListAndDifferentRecipes() {
        val input = """
            菜品：青椒肉丝
            1. 猪里脊 150g 每100g 143千卡
            2. 青椒 100g
            3. 食用油 10g 9kcal/g
            4. 淀粉 5g 共18千卡
            数据来源：中国食物成分表
        """.trimIndent()
        val parsed = IngredientParser.parseStructured(input)
        assertEquals("青椒肉丝", parsed.dishName)
        assertEquals(4, parsed.rows.size)
        assertEquals(214.5, parsed.rows[0].total!!, 0.1)
        assertNull(parsed.rows[1].total)
        assertEquals(90.0, parsed.rows[2].total!!, 0.1)
        assertEquals(18.0, parsed.rows[3].total!!, 0.1)
    }

    @Test fun multipleCuisinesAndUnits() {
        val bowl = IngredientParser.parseStructured("酸奶燕麦碗：无糖酸奶150g每百克62千卡、即食燕麦40克共148千卡、蓝莓50g")
        assertEquals("酸奶燕麦碗", bowl.dishName)
        assertEquals(3, bowl.rows.size)
        assertEquals(93.0, bowl.rows[0].total!!, 0.1)
        assertEquals(148.0, bowl.rows[1].total!!, 0.1)
        assertNull(bowl.rows[2].total)

        val noodles = IngredientParser.parseStructured("菜名：红烧牛肉面\n- 面条：约 200g，热量 220 千卡\n- 牛肉：约 80g，热量 160 千卡\n- 青菜：约 50g（每100g 18kcal）")
        assertEquals("红烧牛肉面", noodles.dishName)
        assertEquals(3, noodles.rows.size)
        assertEquals(389.0, noodles.rows.sumOf { it.total ?: 0.0 }, 0.1)
    }

    @Test fun toggleKjConvertsNumericEnergy() {
        val tofu = IngredientDraft("内酯豆腐", "200", "223", kj = true)
        val asKcal = tofu.toggleKj()
        assertFalse(asKcal.kj)
        assertEquals("53.3", asKcal.energy)
        assertEquals(106.6, asKcal.total!!, 0.1)

        val backToKj = asKcal.toggleKj()
        assertTrue(backToKj.kj)
        assertEquals("223", backToKj.energy)

        val empty = IngredientDraft("未知", "100", "", kj = false).toggleKj()
        assertTrue(empty.kj)
        assertEquals("", empty.energy)
    }
}
