package com.example.nutritracker

import com.example.nutritracker.feature.meal.*
import com.example.nutritracker.data.entity.IntakeType
import com.example.nutritracker.data.entity.Meal
import org.junit.Assert.*
import org.junit.Test

class IngredientParserTest {
    @Test fun alreadyScaledRecipeAndWholeDishUseDifferentBases() {
        val meal = Meal(name = "汤", source = com.example.nutritracker.data.entity.MealSource.RECIPE,
            portionGrams = 200.0, portionLabel = "份", foodItemsJson = "[]")
        val items = listOf(com.example.nutritracker.feature.camera.NutritionResult.FoodItem(weightG = 400.0))
        assertNull(meal.batchWeight())
        assertEquals(1.0, meal.ingredientScale(400.0, items), 0.0)
        assertEquals(0.5, meal.copy(portionLabel = "成品").ingredientScale(100.0, items), 0.0)
        assertEquals(0.5, meal.copy(portionLabel = "整份", portionGrams = 100.0)
            .ingredientScale(50.0, items), 0.0)
    }

    @Test fun editingRecipePreservesFractionAndCookedWeight() {
        val item = com.example.nutritracker.feature.camera.NutritionResult.FoodItem(
            name = "豆腐", weightG = 350.5, calories = 420.0, protein = 20.0, sodiumMg = 50.0)
        for (basis in listOf(100.0, 500.5)) {
            val original = MealEditState(amountStr = (basis / 2).editableGrams())
            val state = original.withIngredients(listOf(item), basis, false)
            assertEquals(original.amountStr, state.amountStr)
            val factor = state.amountStr.toDouble() / 100
            assertEquals(210.0, state.energyStr.toDouble() * factor, 0.00001)
            assertEquals(10.0, state.proteinStr.toDouble() * factor, 0.00001)
            assertEquals(25.0, state.sodiumStr.toDouble() * factor, 0.00001)
        }
        assertEquals("350.5", MealEditState().withIngredients(listOf(item), null, true).amountStr)
    }

    @Test fun editingStandardServingKeepsActualIntake() {
        val item = com.example.nutritracker.feature.camera.NutritionResult.FoodItem(
            name = "样品", weightG = 100.0, calories = 120.0)
        val state = MealEditState(amountStr = "110").withIngredients(
            listOf(item), fixedBasis = null, useKj = false, independentAmount = true)
        assertEquals("110", state.amountStr)
        assertEquals(132.0, state.energyStr.toDouble() * state.amountStr.toDouble() / 100, 0.00001)
    }

    @Test fun editingIngredientScalesMicrosFromOriginal() {
        val base = com.example.nutritracker.feature.camera.NutritionResult.FoodItem(
            name = "豆腐", weightG = 50.0, calories = 60.0, fiberG = 2.5, sodiumMg = 30.0, dish = "汤")
        val row = EditableFoodItem(name = base.name, weightG = "50", calories = "60",
            carbs = "0", protein = "0", fat = "0", kcalPer100 = 120.0, sourceItem = base)
        val item = row.scaleToWeight("150").scaleToWeight("25").toFoodItem("")
        assertEquals(1.25, item.fiberG!!, 0.00001)
        assertEquals(15.0, item.sodiumMg!!, 0.00001)
        assertEquals("汤", item.dish)
    }

    @Test fun editingPreservesFractionalGrams() {
        assertEquals("0.25", 0.25.editableGrams())
        assertEquals("150", 150.0.editableGrams())
        assertEquals("123.456", 123.456.editableGrams())
    }

    @Test fun servingChangesDoNotRedefineFood() {
        val initial = MealEditState(name = "米饭", amountStr = "30", energyStr = "116")
        assertTrue(initial.copy(amountStr = "45.5").sameDefinitionAs(initial))
        assertFalse(initial.copy(energyStr = "117").sameDefinitionAs(initial))
        assertFalse(initial.copy(name = "炒饭").sameDefinitionAs(initial))
    }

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

    @Test fun searchFoodCandidatesPrioritizesPersonalLibraryAndExcludesRecipes() {
        val personalBabyCabbage = com.example.nutritracker.data.entity.Meal(
            id = 10L,
            name = "娃娃菜",
            source = com.example.nutritracker.data.entity.MealSource.CUSTOM,
            energyKcal100 = 13.0,
            carbohydrates100 = 2.8,
            fat100 = 0.2,
            proteins100 = 1.4,
            isFavorite = true
        )
        val recipe = com.example.nutritracker.data.entity.Meal(
            id = 11L,
            name = "娃娃菜豆腐汤",
            source = com.example.nutritracker.data.entity.MealSource.RECIPE,
            energyKcal100 = 40.0
        )
        val archived = com.example.nutritracker.data.entity.Meal(
            id = 12L,
            name = "娃娃菜（旧）",
            source = com.example.nutritracker.data.entity.MealSource.CUSTOM,
            energyKcal100 = 20.0,
            isArchived = true
        )
        val hits = IngredientParser.searchFoodCandidates(
            query = "娃娃菜",
            library = listOf(recipe, archived, personalBabyCabbage),
            limit = 5
        )
        assertTrue(hits.isNotEmpty())
        assertEquals("娃娃菜", hits.first().first.name)
        assertEquals("个人食物库", hits.first().second)
        assertEquals(13.0, hits.first().first.energyKcal100, 0.01)
        assertTrue(hits.none { it.first.name == "娃娃菜豆腐汤" })
        assertTrue(hits.none { it.first.name == "娃娃菜（旧）" })

        val pinyinHits = IngredientParser.searchFoodCandidates(
            query = "wwc",
            library = listOf(personalBabyCabbage),
            limit = 5
        )
        assertTrue(pinyinHits.any { it.first.name == "娃娃菜" && it.second == "个人食物库" })
    }

    @Test fun foodItemFromMealScalesMacrosAndMicros() {
        val meal = com.example.nutritracker.data.entity.Meal(
            id = 1L,
            name = "娃娃菜",
            energyKcal100 = 13.0,
            proteins100 = 1.4,
            fat100 = 0.2,
            carbohydrates100 = 2.8,
            fiber100 = 1.0,
            sodium100 = 50.0
        )
        val item = IngredientParser.foodItemFromMeal(meal, weightG = 150.0, dish = "蔬菜汤")
        assertEquals("娃娃菜", item.name)
        assertEquals(150.0, item.weightG, 0.01)
        assertEquals(19.5, item.calories, 0.01)
        assertEquals(2.1, item.protein, 0.01)
        assertEquals(0.3, item.fat, 0.01)
        assertEquals(4.2, item.carbs, 0.01)
        assertEquals(1.5, item.fiberG!!, 0.01)
        assertEquals(75.0, item.sodiumMg!!, 0.01)
        assertEquals("蔬菜汤", item.dish)
    }

    @Test fun editableFoodItemScalesWithoutDriftWhenWeightChanges() {
        val initial = com.example.nutritracker.feature.meal.EditableFoodItem(
            name = "测试食物",
            weightG = "100",
            calories = "103",
            carbs = "10",
            protein = "5",
            fat = "2",
            kcalPer100 = 103.0,
            carbsPer100 = 10.0,
            proteinPer100 = 5.0,
            fatPer100 = 2.0
        )
        // Simulate erasing weight and typing "110"
        val cleared = initial.scaleToWeight("")
        val scaled = cleared.scaleToWeight("110")
        assertEquals("110", scaled.weightG)
        assertEquals("113.3", scaled.calories)
        assertEquals("11.0", scaled.carbs)
        assertEquals("5.5", scaled.protein)
        assertEquals("2.2", scaled.fat)
        // per100 stays exact
        assertEquals(103.0, scaled.kcalPer100, 0.01)

        // Updating calories directly updates per100
        val editedCal = scaled.withUpdatedCalories("220")
        assertEquals(200.0, editedCal.kcalPer100, 0.01)
        assertEquals("100.0", editedCal.scaleToWeight("50").calories)

        // Applying a meal reference recalculates for current weight
        val babyCabbage = com.example.nutritracker.data.entity.Meal(
            id = 2L,
            name = "娃娃菜",
            energyKcal100 = 13.0,
            carbohydrates100 = 2.8,
            proteins100 = 1.4,
            fat100 = 0.2
        )
        val replaced = editedCal.withMealReference(babyCabbage)
        assertEquals("娃娃菜", replaced.name)
        assertEquals("14.3", replaced.calories)
        assertEquals(13.0, replaced.kcalPer100, 0.01)
    }

    @Test fun rankRecentDishesPrefersFrequentAndRecentAndSameMealType() {
        val today = java.time.LocalDate.of(2026, 12, 20)
        val newestOnce = com.example.nutritracker.data.entity.Meal(
            id = 100L, name = "只吃一次的新菜", source = com.example.nutritracker.data.entity.MealSource.RECIPE,
            foodItemsJson = "[]", portionLabel = "整份"
        )
        val frequentLunch = com.example.nutritracker.data.entity.Meal(
            id = 10L, name = "高频午餐汤", source = com.example.nutritracker.data.entity.MealSource.RECIPE,
            foodItemsJson = "[]", portionLabel = "整份"
        )
        val frequentDinner = com.example.nutritracker.data.entity.Meal(
            id = 20L, name = "高频晚餐汤", source = com.example.nutritracker.data.entity.MealSource.RECIPE,
            foodItemsJson = "[]", portionLabel = "成品"
        )
        fun entry(meal: com.example.nutritracker.data.entity.Meal, type: com.example.nutritracker.data.entity.IntakeType, daysAgo: Long) =
            com.example.nutritracker.data.dao.IntakeWithMeal(
                intake = com.example.nutritracker.data.entity.Intake(
                    mealId = meal.id, intakeType = type, amount = 100.0,
                    dateTime = today.minusDays(daysAgo).atTime(12, 0)
                ),
                meal = meal
            )

        val ranked = com.example.nutritracker.feature.meal.AddMealViewModel.rankRecentDishes(
            meals = listOf(newestOnce, frequentLunch, frequentDinner),
            recentIntakes = listOf(
                entry(newestOnce, com.example.nutritracker.data.entity.IntakeType.LUNCH, 0),
                entry(frequentLunch, com.example.nutritracker.data.entity.IntakeType.LUNCH, 1),
                entry(frequentLunch, com.example.nutritracker.data.entity.IntakeType.LUNCH, 3),
                entry(frequentLunch, com.example.nutritracker.data.entity.IntakeType.LUNCH, 5),
                entry(frequentDinner, com.example.nutritracker.data.entity.IntakeType.DINNER, 1),
                entry(frequentDinner, com.example.nutritracker.data.entity.IntakeType.DINNER, 3),
                entry(frequentDinner, com.example.nutritracker.data.entity.IntakeType.DINNER, 5)
            ),
            currentType = com.example.nutritracker.data.entity.IntakeType.LUNCH,
            referenceDate = today
        )
        assertEquals(listOf("高频午餐汤", "高频晚餐汤", "只吃一次的新菜"), ranked.map { it.name })
    }

    @Test fun toggleWholeConvertsBetweenPer100AndWhole() {
        val tofuPer100 = IngredientDraft("豆腐", "200", "53.3", kj = false, whole = false)
        val asWhole = tofuPer100.toggleWhole()
        assertTrue(asWhole.whole)
        assertEquals("106.6", asWhole.energy)
        assertEquals(106.6, asWhole.total!!, 0.1)

        val backPer100 = asWhole.toggleWhole()
        assertFalse(backPer100.whole)
        assertEquals("53.3", backPer100.energy)
        assertEquals(106.6, backPer100.total!!, 0.1)

        val kjPer100 = IngredientDraft("内酯豆腐", "200", "223", kj = true, whole = false)
        val kjWhole = kjPer100.toggleWhole()
        assertTrue(kjWhole.whole)
        assertTrue(kjWhole.kj)
        assertEquals("446", kjWhole.energy)
        assertEquals(446.0 / 4.184, kjWhole.total!!, 0.1)

        val noGrams = IngredientDraft("未知", "", "120", whole = false).toggleWhole()
        assertTrue(noGrams.whole)
        assertEquals("120", noGrams.energy)
    }

    @Test fun draftsFromDishRestoresCookedWeightMicrosAndUncountedItems() {
        val rows = listOf(
            IngredientDraft(
                name = "盐",
                grams = "0.5",
                energy = "0",
                note = "输入标注",
                dish = "蔬菜汤",
                food = Meal(name = "盐", sodium100 = 38000.0)
            ),
            IngredientDraft(
                name = "豆腐",
                grams = "200",
                energy = "53.3",
                note = "输入标注",
                dish = "蔬菜汤",
                food = Meal(name = "豆腐", proteins100 = 5.0, fiber100 = 0.5, sodium100 = 10.0)
            ),
            IngredientDraft(
                name = "姜丝",
                grams = "",
                energy = "",
                note = "适量 · 请补克重",
                dish = "蔬菜汤"
            )
        )
        val soup = dishSnapshot("蔬菜汤", rows, 650.0)
        val (restored, cookedText) = com.example.nutritracker.feature.meal.AddMealViewModel.draftsFromDish(soup)

        assertEquals("650", cookedText)
        assertEquals(3, restored.size)

        val salt = restored[0]
        assertEquals("盐", salt.name)
        assertEquals("0.5", salt.grams)
        assertFalse(salt.whole)
        assertEquals(38000.0, salt.food!!.sodium100!!, 0.1)

        val tofu = restored[1]
        assertEquals("豆腐", tofu.name)
        assertEquals("200", tofu.grams)
        assertFalse(tofu.whole)
        assertEquals("53.3", tofu.energy)
        assertEquals(106.6, tofu.total!!, 0.1)
        assertEquals(0.5, tofu.food!!.fiber100!!, 0.01)
        assertEquals(10.0, tofu.food!!.sodium100!!, 0.01)
        // Changing grams scales total calories dynamically because whole == false.
        assertEquals(53.3, tofu.copy(grams = "100").total!!, 0.1)

        val ginger = restored[2]
        assertEquals("姜丝", ginger.name)
        assertEquals("", ginger.grams)
        assertEquals("", ginger.energy)
        assertNull(ginger.total)
        assertTrue(ginger.note.contains("适量"))
    }

    @Test fun formatIntakeAmountHandlesVirtualWholeAndUnits() {
        val virtualWhole = Meal(
            name = "汤",
            source = com.example.nutritracker.data.entity.MealSource.RECIPE,
            portionLabel = "整份",
            portionGrams = 100.0,
            foodItemsJson = "[]"
        )
        assertTrue(virtualWhole.isVirtualWholePortion())
        assertEquals("50%", virtualWhole.formatIntakeAmount(50.0, "g"))

        val cookedDish = virtualWhole.copy(portionLabel = "成品", portionGrams = 800.0)
        assertFalse(cookedDish.isVirtualWholePortion())
        assertEquals("400g", cookedDish.formatIntakeAmount(400.0, "g"))

        val milk = Meal(name = "牛奶", source = com.example.nutritracker.data.entity.MealSource.MANUAL)
        assertFalse(milk.isVirtualWholePortion())
        assertEquals("250ml", milk.formatIntakeAmount(250.0, "ml"))
    }
}
