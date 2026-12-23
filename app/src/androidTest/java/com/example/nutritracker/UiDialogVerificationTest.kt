package com.example.nutritracker

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.nutritracker.util.LocalIsChinese
import com.example.nutritracker.data.entity.IntakeType
import com.example.nutritracker.data.entity.Meal
import com.example.nutritracker.data.entity.MealSource
import com.example.nutritracker.feature.camera.AnalysisMode
import com.example.nutritracker.feature.camera.AnalysisResult
import com.example.nutritracker.feature.camera.AnalysisTask
import com.example.nutritracker.feature.camera.NutritionResult
import com.example.nutritracker.feature.camera.TaskStatus
import com.example.nutritracker.ui.components.AiResultReviewDialog
import com.example.nutritracker.ui.theme.NutriTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class UiDialogVerificationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aiResultReviewDialogSupportsDeleteAddLookupAndManualSave() {
        val babyCabbage = Meal(
            id = 42L,
            name = "娃娃菜",
            source = MealSource.CUSTOM,
            energyKcal100 = 13.0,
            carbohydrates100 = 2.8,
            fat100 = 0.2,
            proteins100 = 1.4,
            fiber100 = 1.0,
            isFavorite = true
        )
        val initialResult = NutritionResult(
            mealName = "清炒时蔬",
            totalCalories = 40.0,
            totalCarbs = 5.0,
            totalFat = 1.0,
            totalProtein = 2.0,
            foodItems = listOf(
                NutritionResult.FoodItem(
                    name = "大白菜",
                    weightG = 100.0,
                    calories = 40.0,
                    carbs = 5.0,
                    fat = 1.0,
                    protein = 2.0
                )
            )
        )
        val task = AnalysisTask(
            id = 1,
            mode = AnalysisMode.TEXT,
            textQuery = "清炒时蔬",
            intakeType = IntakeType.LUNCH,
            date = LocalDate.of(2026, 12, 23),
            status = TaskStatus.AWAITING_CONFIRM,
            result = AnalysisResult(nutritionResult = initialResult, thumbnailPath = null)
        )

        var savedCustomMeal: Meal? = null
        var confirmedItems: List<NutritionResult.FoodItem>? = null

        composeRule.setContent {
            CompositionLocalProvider(LocalIsChinese provides true) {
                NutriTrackerTheme {
                    AiResultReviewDialog(
                        task = task,
                        useKj = false,
                        foodLibrary = listOf(babyCabbage),
                        onSaveCustomFood = { meal ->
                            savedCustomMeal = meal
                            Result.success(meal.copy(id = 99L))
                        },
                        onDismiss = {},
                        onDiscard = {},
                        onConfirm = { _, _, _, _, items, _, _ ->
                            confirmedItems = items
                        }
                    )
                }
            }
        }

        // 1. Delete the last remaining item (must allow empty list and disable confirm).
        composeRule.onNodeWithContentDescription("移除子项").performClick()
        composeRule.onNodeWithText("暂无明细", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("确认记录").assertIsNotEnabled()

        // 2. Add a new item via pinyin "wwc", pick personal library candidate 娃娃菜, and save.
        composeRule.onNodeWithText("添加").performClick()
        composeRule.onNodeWithText("食材名称").performTextInput("wwc")
        composeRule.waitUntil(timeoutMillis = 3000) {
            composeRule.onAllNodesWithText("娃娃菜", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("娃娃菜", useUnmergedTree = true)[0].performClick()
        composeRule.onNodeWithText("已引用「娃娃菜」", substring = true).assertIsDisplayed()
        // Save the item edit dialog (confirm button label is "添加" when adding a new item).
        composeRule.onAllNodesWithText("添加").onLast().performClick()
        composeRule.onNodeWithText("娃娃菜").assertIsDisplayed()
        composeRule.onNodeWithText("确认记录").assertIsEnabled()

        // 3. Add an unmatched item, verify unmatched hint + kJ toggle + save-to-library callback.
        composeRule.onNodeWithText("添加").performClick()
        composeRule.onNodeWithText("食材名称").performTextInput("未收录测试菜")
        composeRule.waitUntil(timeoutMillis = 3000) {
            composeRule.onAllNodesWithText("食物库未找到「未收录测试菜」", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("食物库未找到「未收录测试菜」", substring = true).assertIsDisplayed()
        // Enter 100 kcal/100g then toggle kJ -> should convert to ~418.4 kJ, then toggle back to kcal (~100).
        composeRule.onNodeWithText("每100g热量 (kcal)").performScrollTo().performTextInput("100")
        composeRule.onNodeWithText("改千焦").performScrollTo().performClick()
        composeRule.onNodeWithText("改千卡").assertIsDisplayed()
        composeRule.onNodeWithText("每100g热量 (kJ)").assertTextContains("418.4")
        composeRule.onNodeWithText("改千卡").performScrollTo().performClick()
        composeRule.onNodeWithText("每100g热量 (kcal)").assertTextContains("100")
        // Verify save-to-library checkbox is already checked for unmatched manual food, then save.
        composeRule.onNodeWithText("同时建立到个人食物库", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNode(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox) and isToggleable()
        ).assertIsOn()
        composeRule.onAllNodesWithText("添加").onLast().performClick()

        composeRule.waitUntil(timeoutMillis = 3000) {
            savedCustomMeal != null &&
                composeRule.onAllNodesWithText("未收录测试菜").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals("未收录测试菜", savedCustomMeal?.name)
        assertEquals(100.0, savedCustomMeal?.energyKcal100 ?: 0.0, 0.5)

        // 4. Confirm the review dialog and assert callback receives both edited items.
        composeRule.onNodeWithText("确认记录").performClick()
        assertNotNull(confirmedItems)
        assertEquals(2, confirmedItems!!.size)
        assertEquals("娃娃菜", confirmedItems!![0].name)
        assertEquals(13.0, confirmedItems!![0].calories, 0.1)
        assertTrue(confirmedItems!![0].fiberG != null)
        assertEquals("未收录测试菜", confirmedItems!![1].name)
        assertEquals(100.0, confirmedItems!![1].calories, 0.5)
    }
}
