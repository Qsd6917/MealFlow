package com.example.nutritracker

import com.example.nutritracker.data.entity.ActivityLevel
import com.example.nutritracker.data.entity.Gender
import com.example.nutritracker.data.entity.IntakeType
import com.example.nutritracker.data.entity.Meal
import com.example.nutritracker.data.entity.MealSource
import com.example.nutritracker.data.entity.User
import com.example.nutritracker.data.entity.WeightGoal
import com.example.nutritracker.data.entity.WeightLog
import com.example.nutritracker.feature.analytics.AnalyticsViewModel
import com.example.nutritracker.feature.camera.AiFoodAnalyzer
import com.example.nutritracker.feature.camera.BarcodeDecoder
import com.example.nutritracker.feature.meal.AddMealViewModel
import com.example.nutritracker.feature.meal.DishTemplateEntry
import com.example.nutritracker.feature.meal.DishTemplates
import com.example.nutritracker.util.OrphanPhotoCleaner
import com.example.nutritracker.util.WaterGoalCalc
import com.example.nutritracker.worker.AutoBackupRunner
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

class NewFeaturesTest {

    @Test
    fun widgetWaterGoalFollowsAutoVsManualSetting() {
        val user = User(
            birthday = LocalDate.of(1995, 1, 1),
            heightCm = 175.0,
            weightKg = 70.0,
            gender = Gender.MALE,
            activityLevel = ActivityLevel.SEDENTARY,
            weightGoal = WeightGoal.MAINTAIN
        )
        // 70 * 35 = 2450 ml
        assertEquals(2450, WaterGoalCalc.effectiveGoalMl(user, manualGoalMl = 1800, autoEnabled = true, referenceDate = LocalDate.of(2026, 12, 23)))
        assertEquals(1800, WaterGoalCalc.effectiveGoalMl(user, manualGoalMl = 1800, autoEnabled = false, referenceDate = LocalDate.of(2026, 12, 23)))
    }

    @Test
    fun weightMovingAverageUsesCalendar7DayWindowWithWarmup() {
        val base = LocalDate.of(2026, 12, 1)
        val logs = listOf(
            WeightLog(date = base.minusDays(2), weightKg = 70.0), // warmup point
            WeightLog(date = base, weightKg = 69.0),
            WeightLog(date = base.plusDays(1), weightKg = 68.0),
            WeightLog(date = base.plusDays(10), weightKg = 67.0) // gap > 7 days
        )
        val points = AnalyticsViewModel.computeWeightTrendPoints(
            allLogs = logs,
            windowStart = base,
            windowEnd = base.plusDays(20)
        )
        assertEquals(3, points.size)
        // day 0: avg(70.0, 69.0) = 69.5
        assertEquals(69.5, points[0].movingAvg7dKg!!, 0.001)
        // day 1: avg(70.0, 69.0, 68.0) = 69.0
        assertEquals(69.0, points[1].movingAvg7dKg!!, 0.001)
        // day 10: only 67.0 inside [day 4..day 10]
        assertEquals(67.0, points[2].movingAvg7dKg!!, 0.001)
    }

    @Test
    fun weightMovingAverageHandlesSinglePointAnd90DayWindow() {
        val today = LocalDate.of(2026, 12, 23)
        val single = AnalyticsViewModel.computeWeightTrendPoints(
            allLogs = listOf(WeightLog(date = today, weightKg = 65.2)),
            windowStart = today.minusDays(89),
            windowEnd = today
        )
        assertEquals(1, single.size)
        assertEquals(65.2, single.first().movingAvg7dKg!!, 0.001)

        val logs = (0..100).map { WeightLog(date = today.minusDays(it.toLong()), weightKg = 65.0 + it * 0.1) }
        val q = AnalyticsViewModel.computeWeightTrendPoints(logs, today.minusDays(89), today)
        assertEquals(90, q.size)
        assertEquals(today.minusDays(89), q.first().date)
        assertEquals(today, q.last().date)
    }

    @Test
    fun dishTemplatesPinHideAliasAndExportImport() {
        val m1 = Meal(id = 1, name = "番茄蛋汤", source = MealSource.RECIPE, portionLabel = "整份", foodItemsJson = "[]")
        val m2 = Meal(id = 2, name = "鸡胸沙拉", source = MealSource.RECIPE, portionLabel = "整份", foodItemsJson = "[]")
        val m3 = Meal(id = 3, name = "清炒西兰花", source = MealSource.RECIPE, portionLabel = "整份", foodItemsJson = "[]")

        var prefs = emptyMap<String, DishTemplateEntry>()
        prefs = DishTemplates.applyTogglePin(prefs, "清炒西兰花")
        prefs = DishTemplates.applyToggleHidden(prefs, "鸡胸沙拉")
        prefs = DishTemplates.applySetAlias(prefs, "清炒西兰花", "减脂西兰花")

        val ranked = AddMealViewModel.rankRecentDishes(
            meals = listOf(m1, m2, m3),
            recentIntakes = emptyList(),
            currentType = IntakeType.LUNCH,
            referenceDate = LocalDate.of(2026, 12, 23),
            prefs = prefs
        )
        assertEquals(listOf("清炒西兰花", "番茄蛋汤"), ranked.map { it.name })
        assertEquals("减脂西兰花", prefs["清炒西兰花"]?.displayName())

        val json = DishTemplates.exportJsonFrom(prefs)
        assertNotNull(json)
        val (merged, count) = DishTemplates.importJsonInto(
            current = mapOf("番茄蛋汤" to DishTemplateEntry(name = "番茄蛋汤", pinned = true)),
            json = json!!,
            merge = true
        )
        assertEquals(2, count)
        assertTrue(merged["番茄蛋汤"]?.pinned == true)
        assertTrue(merged["清炒西兰花"]?.pinned == true)
        assertTrue(merged["鸡胸沙拉"]?.hidden == true)
    }

    @Test
    fun orphanPhotoCleanerProtectsReferencedGracePeriodAndOutsideFiles() {
        val root = Files.createTempDirectory("orphan-test").toFile()
        val thumbDir = File(root, "meal_thumbnails").apply { mkdirs() }
        try {
            val activeFile = File(thumbDir, "active.jpg").apply { writeBytes(ByteArray(100)) }
            val archivedFile = File(thumbDir, "archived.jpg").apply { writeBytes(ByteArray(120)) }
            val taskFile = File(thumbDir, "pending_task.jpg").apply { writeBytes(ByteArray(80)) }
            val freshFile = File(thumbDir, "fresh.jpg").apply { writeBytes(ByteArray(90)) }
            val orphanFile = File(thumbDir, "orphan.jpg").apply { writeBytes(ByteArray(256)) }
            val outsideFile = File(root, "outside.jpg").apply { writeBytes(ByteArray(50)) }

            val now = System.currentTimeMillis()
            val oldTime = now - 10 * 60_000L
            listOf(activeFile, archivedFile, taskFile, orphanFile, outsideFile).forEach { it.setLastModified(oldTime) }
            freshFile.setLastModified(now - 5_000L)

            val scan = OrphanPhotoCleaner.scanOrphanFiles(
                thumbnailDir = thumbDir,
                referencedPaths = setOf(activeFile.absolutePath, archivedFile.absolutePath, taskFile.absolutePath),
                nowMs = now
            )
            assertEquals(listOf(orphanFile.name), scan.files.map { it.name })
            assertEquals(256L, scan.totalBytes)

            val (deleted, freed) = OrphanPhotoCleaner.deleteOrphanFiles(thumbDir, listOf(orphanFile, outsideFile))
            assertEquals(1, deleted)
            assertEquals(256L, freed)
            assertTrue(!orphanFile.exists())
            assertTrue(outsideFile.exists())
            assertTrue(activeFile.exists())
            assertTrue(archivedFile.exists())
            assertTrue(taskFile.exists())
            assertTrue(freshFile.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun autoBackupPruneOnlyRemovesOldAutoBackups() {
        val files = listOf(
            "MealFlow_auto_20261201_080000.zip",
            "MealFlow_auto_20261205_080000.zip",
            "MealFlow_auto_20261210_080000.zip",
            "MealFlow_auto_20261215_080000.zip",
            "MealFlow_20261201_manual.zip",
            "notes.txt",
            "MealFlow_auto_20261220_080000.zip"
        )
        val toDelete = AutoBackupRunner.selectFilesToPrune(files, keepCount = 3)
        assertEquals(
            listOf("MealFlow_auto_20261205_080000.zip", "MealFlow_auto_20261201_080000.zip"),
            toDelete
        )
        assertTrue(AutoBackupRunner.selectFilesToPrune(files, keepCount = 5).isEmpty())
    }

    @Test
    fun barcodeDecoderDecodesEan13AndEan8AndFiltersInvalidLengths() {
        assertNull(BarcodeDecoder.normalizeProductBarcode("12345"))
        assertNull(BarcodeDecoder.normalizeProductBarcode("abc-def"))
        assertEquals("6901234567892", BarcodeDecoder.normalizeProductBarcode(" 6901234567892 "))

        // Render EAN-13 into a YUV Y-plane byte array
        val ean13 = "6901234567892"
        val matrix = MultiFormatWriter().encode(ean13, BarcodeFormat.EAN_13, 300, 120)
        val yBytes = ByteArray(matrix.width * matrix.height) { idx ->
            val x = idx % matrix.width
            val y = idx / matrix.width
            if (matrix.get(x, y)) 0.toByte() else 255.toByte()
        }
        assertEquals(ean13, BarcodeDecoder.decodeYuvPlane(yBytes, matrix.width, matrix.height, 0))

        // Render EAN-8
        val ean8 = "96385074"
        val m8 = MultiFormatWriter().encode(ean8, BarcodeFormat.EAN_8, 240, 100)
        val y8 = ByteArray(m8.width * m8.height) { idx ->
            val x = idx % m8.width
            val y = idx / m8.width
            if (m8.get(x, y)) 0.toByte() else 255.toByte()
        }
        assertEquals(ean8, BarcodeDecoder.decodeYuvPlane(y8, m8.width, m8.height, 0))
    }

    @Test
    fun parseNutritionLabelAiJsonConvertsKjAndPerServing() {
        val raw = """
            {
              "choices": [{
                "message": {
                  "content": "```json\n{\"name\":\"燕麦饼干\",\"basis_grams\":30,\"basis_unit\":\"g\",\"energy_value\":627.6,\"energy_unit\":\"kJ\",\"protein_g\":3,\"fat_g\":6,\"carbs_g\":18,\"sodium_mg\":90}\n```"
                }
              }]
            }
        """.trimIndent()
        val res = AiFoodAnalyzer.parseNutritionLabelJson(raw)
        assertNotNull(res)
        assertEquals("燕麦饼干", res!!.name)
        val meal = res.toMealPer100()
        assertNotNull(meal)
        // 627.6 kJ = 150 kcal per 30g => 500 kcal per 100g
        assertEquals(500.0, meal!!.energyKcal100, 0.2)
        assertEquals(10.0, meal.proteins100, 0.01)
        assertEquals(20.0, meal.fat100, 0.01)
        assertEquals(60.0, meal.carbohydrates100, 0.01)
        assertEquals(300.0, meal.sodium100!!, 0.01)
        assertTrue(res.toCanonicalLabelText().contains("每30克"))

        // Empty/invalid payload returns null
        assertNull(AiFoodAnalyzer.parseNutritionLabelJson("""{"choices":[{"message":{"content":"无数据"}}]}"""))
    }
}
