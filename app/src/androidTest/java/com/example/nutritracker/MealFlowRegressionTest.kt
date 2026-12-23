package com.example.nutritracker

import android.content.ContextWrapper
import android.os.Looper
import androidx.room.Room
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.nutritracker.feature.meal.AddMealViewModel
import com.example.nutritracker.feature.meal.IngredientDraft
import com.example.nutritracker.feature.meal.MealEditViewModel
import com.example.nutritracker.feature.meal.dishSnapshot
import com.example.nutritracker.feature.meal.ingredientScale
import com.example.nutritracker.feature.meal.parts
import com.example.nutritracker.feature.camera.NutritionResult
import com.example.nutritracker.util.CryptoManager
import com.google.gson.Gson
import androidx.test.platform.app.InstrumentationRegistry
import com.example.nutritracker.data.*
import com.example.nutritracker.data.entity.*
import com.example.nutritracker.data.repository.*
import com.example.nutritracker.feature.meal.NutritionLabelParser
import com.example.nutritracker.feature.meal.PersonalBarcodes
import com.example.nutritracker.util.DayBoundaryCalc
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MealFlowRegressionTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext

    private suspend fun withDatabase(block: suspend (AppDatabase) -> Unit) {
        val db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        try { block(db) } finally { db.close() }
    }

    @Test
    fun halfDishEditPreservesServingAndHonorsSync() = runBlocking {
        withDatabase { db ->
            val days = DayBoundaryCalc()
            val meals = MealRepository(db.mealDao(), db.intakeDao())
            val intakes = IntakeRepository(db.intakeDao(), days)
            val gson = Gson()
            for (sync in listOf(false, true)) {
                val item = NutritionResult.FoodItem(name = "豆腐", weightG = 300.0,
                    calories = 240.0, sodiumMg = 36.0)
                val mealId = meals.upsert(Meal(name = "汤", source = MealSource.RECIPE,
                    portionGrams = 100.0, portionLabel = "整份", energyKcal100 = 240.0,
                    sodium100 = 36.0, foodItemsJson = gson.toJson(listOf(item))))
                val row = Intake(mealId = mealId, intakeType = IntakeType.LUNCH,
                    amount = 50.0, dateTime = LocalDateTime.now())
                val id = intakes.upsert(row)
                val other = intakes.upsert(row.copy(amount = 25.0))
                withContext(Dispatchers.Main) {
                    val vm = MealEditViewModel(app, SavedStateHandle(mapOf("intakeId" to id)),
                        meals, intakes, TrackedDayRepository(db.trackedDayDao()),
                        SettingsRepository(app, CryptoManager()), days, RoomTransactionRunner(db), gson)
                    try {
                        withTimeout(5000) { while (vm.intakeType != IntakeType.LUNCH || vm.foodItems.isEmpty()) delay(10) }
                        vm.syncToLibrary = sync
                        vm.updateFoodItem(vm.foodItems.single().id) { it.scaleToWeight("150") }
                        assertEquals(60.0, vm.displayTotalKcal(), 0.0001)
                        vm.save()
                        vm.save()
                        withTimeout(5000) { while (!vm.isSaveCompleted && vm.validationError == null) delay(10) }
                        assertNull(vm.validationError)
                    } finally { vm.viewModelScope.cancel() }
                }
                val saved = intakes.getById(id)!!
                assertEquals(50.0, saved.amount, 0.0)
                assertEquals(sync, saved.mealId == mealId)
                assertEquals(120.0, meals.getById(saved.mealId)!!.energyKcal100, 0.0001)
                assertEquals(18.0, meals.getById(saved.mealId)!!.sodium100!!, 0.0001)
                assertEquals(if (sync) 120.0 else 240.0,
                    meals.getById(intakes.getById(other)!!.mealId)!!.energyKcal100, 0.0001)
            }
            assertEquals(4, intakes.getAll().size)
            assertEquals(3, meals.getAll().size)
        }
    }

    @Test
    fun standardServingKeepsActualAmountAndRejectsConcurrentEdits() = runBlocking {
        withDatabase { db ->
            val days = DayBoundaryCalc()
            val meals = MealRepository(db.mealDao(), db.intakeDao())
            val intakes = IntakeRepository(db.intakeDao(), days)
            val gson = Gson()
            val item = NutritionResult.FoodItem(name = "样品", weightG = 100.0, calories = 120.0)
            val mealId = meals.upsert(Meal(name = "样品", source = MealSource.CUSTOM,
                portionGrams = 20.0, portionLabel = "个", energyKcal100 = 120.0,
                foodItemsJson = gson.toJson(listOf(item))))
            val row = Intake(mealId = mealId, intakeType = IntakeType.LUNCH,
                amount = 110.0, dateTime = LocalDateTime.now())
            val id = intakes.upsert(row)
            withContext(Dispatchers.Main) {
                val vm = MealEditViewModel(app, SavedStateHandle(mapOf("intakeId" to id)),
                    meals, intakes, TrackedDayRepository(db.trackedDayDao()),
                    SettingsRepository(app, CryptoManager()), days, RoomTransactionRunner(db), gson)
                try {
                    withTimeout(5000) { while (vm.foodItems.isEmpty()) delay(10) }
                    vm.updateFoodItem(vm.foodItems.single().id) { it.copy(name = "改名") }
                    assertTrue(vm.independentAmount)
                    assertEquals(132.0, vm.displayTotalKcal(), 0.0001)
                    intakes.upsert(row.copy(id = id, amount = 150.0))
                    vm.save()
                    withTimeout(5000) { while (vm.validationError == null && !vm.isSaveCompleted) delay(10) }
                    assertFalse(vm.isSaveCompleted)
                    assertNotNull(vm.validationError)
                } finally { vm.viewModelScope.cancel() }
            }
            assertEquals(150.0, intakes.getById(id)!!.amount, 0.0)
            assertEquals(1, meals.getAll().size)
        }
    }

    @Test
    fun deletingLibraryFoodKeepsRecipeIngredientsAndSharedPhotos() = runBlocking {
        withDatabase { db ->
            val meals = MealRepository(db.mealDao(), db.intakeDao())
            val food = Meal(name = "样品", localImagePath = "shared.jpg")
            val id = meals.upsert(food)
            val other = meals.upsert(food.copy(name = "另一份"))
            val recipe = db.recipeDao().upsertRecipe(Recipe(name = "测试食谱"))
            db.recipeDao().insertIngredients(listOf(
                RecipeIngredient(recipeId = recipe, mealId = id, amountGrams = 30.0)
            ))
            assertFalse(meals.deleteOrArchive(id).physicallyDeleted)
            assertTrue(meals.getById(id)!!.isArchived)
            assertEquals(id, db.recipeDao().getAllIngredients().single().mealId)
            val result = meals.deleteOrArchive(other)
            assertTrue(result.physicallyDeleted)
            assertNull(result.deletedImagePath)
        }
    }

    @Test
    fun labelAndPortionUseOneRoomRow() = runBlocking {
        withDatabase { db ->
            val meals = MealRepository(db.mealDao(), db.intakeDao())
            val label = NutritionLabelParser.parse("每份30克 能量150千卡 Saturated Fat 1g Total Fat 3g", "样品")!!
            val saved = meals.ensureStored(label)
            val target = meals.ensureStored(saved)
            db.intakeDao().upsert(Intake(mealId = target.id, amount = 30.0,
                intakeType = IntakeType.LUNCH, dateTime = LocalDateTime.now()))
            assertEquals(150.0, meals.getAll().single().energyKcal100 * 0.3, 0.01)
            assertEquals(10.0, target.fat100, 0.01)
            assertEquals(saved.id, db.intakeDao().getAll().single().mealId)
        }
    }

    @Test
    fun barcodeDiskAccessOffMainAndRestoreRollback() = runBlocking {
        val dir = Files.createTempDirectory(app.cacheDir.toPath(), "meal-test").toFile()
        val isolated = object : ContextWrapper(app) {
            override fun getFilesDir(): File {
                check(Looper.myLooper() != Looper.getMainLooper())
                return dir
            }
        }
        try {
            PersonalBarcodes.reload(isolated)
            withContext(Dispatchers.Main) {
                PersonalBarcodes.save(isolated, "12345678", Meal(name = "样品"))
                assertEquals("样品", PersonalBarcodes.find(isolated, "12345678")?.name)
            }
            val original = File(dir, "personal_barcodes.json").readText()
            val archive = ByteArrayOutputStream()
            ZipOutputStream(archive).use { zip ->
                fun entry(name: String, text: String) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(text.toByteArray())
                }
                entry("data.json", """{"meals":[{"id":5,"name":"测试","source":"MANUAL","energyKcal100":50}]}""")
                entry("personal_barcodes.json", """[{"barcode":"88888888","name":"新食物"}]""")
                entry("images/new.jpg", "test")
            }
            withDatabase { db ->
                val tx = RoomTransactionRunner(db)
                val dbc = DayBoundaryCalc()
                val failing = object : DatabaseTransactionRunner {
                    override suspend fun <T> runInTransaction(block: suspend () -> T): T =
                        tx.runInTransaction {
                            block()
                            check(db.mealDao().getAll().size == 1)
                            check(PersonalBarcodes.lookup("88888888") != null)
                            check(File(dir, "images/new.jpg").exists())
                            error("abort")
                        }
                }
                val manager = DataExportManager(isolated, MealRepository(db.mealDao(), db.intakeDao()),
                    IntakeRepository(db.intakeDao(), dbc), RecipeRepository(db.recipeDao(), tx),
                    TrackedDayRepository(db.trackedDayDao()), ActivityRepository(db.activityDao(), dbc),
                    WeightLogRepository(db.weightLogDao()), WaterIntakeRepository(db.waterIntakeDao(), dbc),
                    UserRepository(db.userDao()), null, failing)
                val failure = runCatching {
                    manager.importFromStream(archive.toByteArray().inputStream(), File(dir, "images"))
                }.exceptionOrNull()
                assertEquals("abort", failure?.message)
                assertTrue(db.mealDao().getAll().isEmpty())
                assertNull(PersonalBarcodes.lookup("88888888"))
                assertEquals(original, File(dir, "personal_barcodes.json").readText())
                assertEquals(listOf("personal_barcodes.json"), dir.list()!!.toList())
            }
        } finally {
            PersonalBarcodes.reload(app)
            check(dir.deleteRecursively())
        }
    }

    @Test
    fun restorePreservesSameNameFoodsAndRejectsOversizeImages() = runBlocking {
        val dir = Files.createTempDirectory(app.cacheDir.toPath(), "restore-test").toFile()
        try {
            withDatabase { db ->
                val tx = RoomTransactionRunner(db)
                val dbc = DayBoundaryCalc()
                val manager = DataExportManager(null, MealRepository(db.mealDao(), db.intakeDao()),
                    IntakeRepository(db.intakeDao(), dbc), RecipeRepository(db.recipeDao(), tx),
                    TrackedDayRepository(db.trackedDayDao()), ActivityRepository(db.activityDao(), dbc),
                    WeightLogRepository(db.weightLogDao()), WaterIntakeRepository(db.waterIntakeDao(), dbc),
                    UserRepository(db.userDao()), null, tx)
                val archive = ByteArrayOutputStream()
                ZipOutputStream(archive).use { zip ->
                    zip.putNextEntry(ZipEntry("data.json"))
                    zip.write("""{"meals":[{"id":5,"name":"牛奶","energyKcal100":60},
                        {"id":6,"name":"牛奶","energyKcal100":40}]}""".toByteArray())
                }
                val images = File(dir, "images")
                repeat(2) { manager.importFromStream(archive.toByteArray().inputStream(), images) }
                assertEquals(listOf(40.0, 60.0), db.mealDao().getAll().map { it.energyKcal100 }.sorted())
                archive.reset()
                ZipOutputStream(archive).use { zip ->
                    zip.putNextEntry(ZipEntry("images/large.jpg"))
                    val block = ByteArray(65536)
                    repeat(33 * 16) { zip.write(block) }
                }
                val failure = runCatching {
                    manager.importFromStream(archive.toByteArray().inputStream(), images)
                }.exceptionOrNull()
                assertEquals("Backup size limit exceeded", failure?.message)
                assertTrue(dir.list()!!.isEmpty())
                assertEquals(2, db.mealDao().getAll().size)
            }
        } finally {
            check(dir.deleteRecursively())
        }
    }

    @Test
    fun saveDraftCreatesTrackedDaySnapshotAndSupportsReuse() = runBlocking {
        withDatabase { db ->
            val tx = RoomTransactionRunner(db)
            val days = DayBoundaryCalc()
            val meals = MealRepository(db.mealDao(), db.intakeDao())
            val intakes = IntakeRepository(db.intakeDao(), days)
            val trackedDays = TrackedDayRepository(db.trackedDayDao())
            val settings = SettingsRepository(app, CryptoManager())
            val today = java.time.LocalDate.now()
            val vm = withContext(Dispatchers.Main) {
                AddMealViewModel(
                    appContext = app,
                    savedStateHandle = SavedStateHandle(
                        mapOf("intakeTypeId" to IntakeType.LUNCH.ordinal, "date" to today.toEpochDay())
                    ),
                    http = okhttp3.OkHttpClient(),
                    tx = tx,
                    mealRepo = meals,
                    intakeRepo = intakes,
                    recipeRepo = RecipeRepository(db.recipeDao(), tx),
                    recipeIntakeManager = RecipeIntakeManager(
                        app, meals, intakes, trackedDays, settings, days, Gson()
                    ),
                    trackedDayRepo = trackedDays,
                    settingsRepo = settings,
                    dayBoundaryCalc = days,
                    aiAnalysisManager = com.example.nutritracker.feature.camera.AiAnalysisManager(
                        app, okhttp3.OkHttpClient(), Gson(), tx, meals, intakes, trackedDays, settings, days
                    )
                )
            }
            try {
                val tofu = Meal(name = "豆腐", energyKcal100 = 50.0, proteins100 = 5.0, sodium100 = 20.0)
                val soupRows = listOf(
                    IngredientDraft("豆腐", "200", "50", food = tofu, dish = "白菜豆腐汤"),
                    IngredientDraft("姜丝", "", "", note = "适量 · 请补克重", dish = "白菜豆腐汤"),
                    IngredientDraft("牛奶", "250", "60", volume = true)
                )
                withContext(Dispatchers.Main) {
                    vm.cooked = "500"
                    vm.percent = "50"
                    vm.review(soupRows)
                    var done = false
                    vm.saveDraft(IntakeType.LUNCH, today) { done = true }
                    withTimeout(5000) { while (!done) delay(10) }
                }
                assertNotNull(trackedDays.getByDate(today))
                val savedIntakes = intakes.getAll()
                assertEquals(2, savedIntakes.size)
                val soupIntake = savedIntakes.first { it.unit == "g" }
                val milkIntake = savedIntakes.first { it.unit == "ml" }
                assertEquals(250.0, soupIntake.amount, 0.01)
                assertEquals(250.0, milkIntake.amount, 0.01)

                val soupMeal = meals.getById(soupIntake.mealId)!!
                assertEquals(0.5, soupMeal.ingredientScale(soupIntake.amount, soupMeal.parts()), 0.0001)
                val (reused, cooked) = AddMealViewModel.draftsFromDish(soupMeal)
                assertEquals("500", cooked)
                assertEquals(2, reused.size)
                assertFalse(reused[0].whole)
                assertEquals(20.0, reused[0].food!!.sodium100!!, 0.01)
                assertNull(reused[1].total)
            } finally {
                vm.viewModelScope.cancel()
            }
        }
    }
}
