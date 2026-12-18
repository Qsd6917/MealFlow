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
}
