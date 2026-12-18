package com.example.nutritracker.feature.meal

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nutritracker.data.dao.IntakeWithMeal
import com.example.nutritracker.data.dao.RecipeWithIngredients
import com.example.nutritracker.data.entity.*
import com.example.nutritracker.data.repository.*
import com.example.nutritracker.feature.camera.AiAnalysisManager
import com.example.nutritracker.feature.camera.AnalysisTask
import com.example.nutritracker.feature.camera.NutritionResult
import com.example.nutritracker.util.DayBoundaryCalc
import com.example.nutritracker.util.LocaleHelper
import com.example.nutritracker.widget.NutriTrackerWidgetUpdater
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject

enum class ManualEntryMode(val label: String, val labelEn: String) {
    PER_100G("每100g", "Per 100g"),
    WHOLE_PORTION("按整份", "Per Serving"),
    QUICK_ADD("极速快记", "Quick Add");

    fun displayLabel(isZh: Boolean): String = if (isZh) label else labelEn
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddMealViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    savedStateHandle: SavedStateHandle,
    private val http: okhttp3.OkHttpClient,
    private val tx: DatabaseTransactionRunner,
    private val mealRepo: MealRepository,
    private val intakeRepo: IntakeRepository,
    private val recipeRepo: RecipeRepository,
    private val recipeIntakeManager: RecipeIntakeManager,
    private val trackedDayRepo: TrackedDayRepository,
    private val settingsRepo: SettingsRepository,
    private val dayBoundaryCalc: DayBoundaryCalc,
    private val aiAnalysisManager: AiAnalysisManager
) : ViewModel() {

    data class RecentIntake(val meal: Meal, val amount: Double, val kcal: Double)

    private val initialTypeId: Int = savedStateHandle["intakeTypeId"] ?: 0
    private val initialDateEpoch: Long = savedStateHandle["date"] ?: LocalDate.now().toEpochDay()

    private val _intakeType = MutableStateFlow(IntakeType.entries.getOrElse(initialTypeId) { IntakeType.BREAKFAST })
    private val _date = MutableStateFlow(LocalDate.ofEpochDay(initialDateEpoch))
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val useKj: StateFlow<Boolean> = settingsRepo.useKj
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val todayIntakes: StateFlow<List<IntakeWithMeal>> = combine(
        _intakeType,
        _date,
        settingsRepo.dayBoundaryMinutes
    ) { type, date, offset ->
        Triple(type, date, offset)
    }.flatMapLatest { (type, date, offset) ->
        intakeRepo.getWithMealByTypeAndLogicalDayFlow(type, date, offset)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentIntakes: StateFlow<List<RecentIntake>> = combine(
        _intakeType.flatMapLatest { type -> intakeRepo.getRecentWithMealByTypeFlow(type, 30) },
        todayIntakes
    ) { recentList, todayList ->
        val todayMealIds = todayList.map { it.meal.id }.toSet()
        recentList
            .filter { it.meal.id !in todayMealIds }
            .distinctBy { it.meal.id }
            .take(8)
            .map {
                RecentIntake(
                    meal = it.meal,
                    amount = it.intake.amount,
                    kcal = it.meal.energyKcal100 * it.intake.amount / 100.0
                )
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredLibraryMeals: StateFlow<List<Meal>> = combine(
        mealRepo.getLibraryFlow(),
        _searchQuery
    ) { meals, query ->
        val q = query.trim()
        if (q.isEmpty()) emptyList()
        else (meals + IngredientParser.pantry).filter { it.name.contains(q, ignoreCase = true) }.distinctBy { it.name }.take(15)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recipes: StateFlow<List<RecipeWithIngredients>> = combine(
        recipeRepo.getAllWithIngredientsFlow(),
        _searchQuery
    ) { all, query ->
        val q = query.trim()
        if (q.isEmpty()) all
        else all.filter { it.recipe.name.contains(q, ignoreCase = true) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val aiTasks: StateFlow<List<AnalysisTask>> = aiAnalysisManager.tasks
    val aiActiveCount: StateFlow<Int> = aiAnalysisManager.activeJobCount
    val pendingConfirmTasks: StateFlow<List<AnalysisTask>> = aiAnalysisManager.pendingConfirmTasks
    val failedTasks: StateFlow<List<AnalysisTask>> = aiAnalysisManager.failedTasks
    val analysisError: StateFlow<String?> = aiAnalysisManager.analysisError
    val analysisSuccess: SharedFlow<String> = aiAnalysisManager.analysisSuccess

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setTargetContext(type: IntakeType, date: LocalDate) {
        _intakeType.value = type
        _date.value = date
    }

    fun clearAnalysisError() = aiAnalysisManager.clearError()

    fun analyzeAndCreateMeals(
        context: Context,
        uris: List<Uri>,
        intakeType: IntakeType,
        notes: String = "",
        date: LocalDate
    ) {
        aiAnalysisManager.analyzeAndCreateMeals(context, uris, intakeType, notes, date)
    }

    fun analyzeTextMeal(description: String, intakeType: IntakeType, date: LocalDate) {
        aiAnalysisManager.analyzeTextMeal(description, intakeType, date)
    }

    fun cancelAiTask(taskId: Int) = aiAnalysisManager.cancelTask(taskId)
    fun retryAiTask(taskId: Int) = aiAnalysisManager.retryTask(taskId)
    fun dismissAiTask(taskId: Int) = aiAnalysisManager.dismissTask(taskId)

    fun confirmAiTask(
        taskId: Int,
        mealName: String,
        intakeType: IntakeType,
        date: LocalDate,
        multiplier: Double,
        items: List<NutritionResult.FoodItem>,
        fallbackResult: NutritionResult,
        thumbnailPath: String?
    ) {
        aiAnalysisManager.confirmTask(
            taskId = taskId,
            mealName = mealName,
            intakeType = intakeType,
            date = date,
            multiplier = multiplier,
            editedItems = items,
            fallbackResult = fallbackResult,
            thumbnailPath = thumbnailPath
        )
    }

    fun quickAddIntake(meal: Meal, amount: Double, intakeType: IntakeType, date: LocalDate) {
        if (amount <= 0.0) return
        viewModelScope.launch {
            val dateTime = resolveDateTime(date)
            val storedId = if (meal.id == 0L) mealRepo.upsert(meal) else meal.id
            intakeRepo.upsert(
                Intake(
                    mealId = storedId,
                    intakeType = intakeType,
                    amount = amount,
                    unit = "g",
                    dateTime = dateTime
                )
            )
            trackedDayRepo.saveGoalSnapshot(date, 0.0, 0.0, 0.0, 0.0)
            NutriTrackerWidgetUpdater.enqueueUpdate(appContext)
        }
    }

    fun logRecipe(recipeWithIngredients: RecipeWithIngredients, servings: Double, intakeType: IntakeType, date: LocalDate) {
        viewModelScope.launch {
            recipeIntakeManager.logRecipe(recipeWithIngredients, servings, intakeType, date)
        }
    }

    fun createManualMeal(
        mode: ManualEntryMode,
        name: String,
        kcalInput: Double,
        carbsInput: Double,
        fatInput: Double,
        proteinInput: Double,
        weightGrams: Double,
        portionLabel: String?,
        fiberInput: Double?,
        sugarsInput: Double?,
        satFatInput: Double?,
        sodiumInput: Double?,
        cholesterolInput: Double?,
        intakeType: IntakeType,
        date: LocalDate
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val safeWeight = when (mode) {
                ManualEntryMode.QUICK_ADD -> 100.0
                else -> weightGrams.coerceAtLeast(1.0)
            }
            val scaleTo100 = when (mode) {
                ManualEntryMode.PER_100G -> 1.0
                ManualEntryMode.WHOLE_PORTION -> 100.0 / safeWeight
                ManualEntryMode.QUICK_ADD -> 1.0
            }

            val mealId = mealRepo.upsert(
                Meal(
                    name = name.trim(),
                    source = MealSource.MANUAL,
                    energyKcal100 = (kcalInput * scaleTo100).coerceAtLeast(0.0),
                    carbohydrates100 = (carbsInput * scaleTo100).coerceAtLeast(0.0),
                    fat100 = (fatInput * scaleTo100).coerceAtLeast(0.0),
                    proteins100 = (proteinInput * scaleTo100).coerceAtLeast(0.0),
                    fiber100 = fiberInput?.times(scaleTo100)?.coerceAtLeast(0.0),
                    sugars100 = sugarsInput?.times(scaleTo100)?.coerceAtLeast(0.0),
                    saturatedFat100 = satFatInput?.times(scaleTo100)?.coerceAtLeast(0.0),
                    sodium100 = sodiumInput?.times(scaleTo100)?.coerceAtLeast(0.0),
                    cholesterol100 = cholesterolInput?.times(scaleTo100)?.coerceAtLeast(0.0),
                    portionLabel = if (mode == ManualEntryMode.WHOLE_PORTION) {
                        portionLabel?.takeIf { it.isNotBlank() }
                            ?: LocaleHelper.tr(LocaleHelper.isChinese(appContext), "份", "serving")
                    } else null,
                    portionGrams = if (mode == ManualEntryMode.WHOLE_PORTION) safeWeight else null
                )
            )

            intakeRepo.upsert(
                Intake(
                    mealId = mealId,
                    intakeType = intakeType,
                    amount = safeWeight,
                    dateTime = resolveDateTime(date)
                )
            )
            trackedDayRepo.saveGoalSnapshot(date, 0.0, 0.0, 0.0, 0.0)
            NutriTrackerWidgetUpdater.enqueueUpdate(appContext)
        }
    }

    val library = mealRepo.getLibraryFlow()
    val pastDishes = mealRepo.getAllFlow().map { meals -> meals.filter { !it.isArchived && it.source==MealSource.RECIPE && it.foodItemsJson!=null && it.portionLabel in listOf("整份","成品") }.sortedByDescending { it.id }.distinctBy { it.name } }
    var draft by androidx.compose.runtime.mutableStateOf<List<IngredientDraft>>(emptyList())
        private set
    var importText by androidx.compose.runtime.mutableStateOf("")
    var saving by androidx.compose.runtime.mutableStateOf(false)
        private set
    var failure by androidx.compose.runtime.mutableStateOf(false)
        private set

    fun review(rows: List<IngredientDraft>) {
        if (!saving) { draft = rows; failure = false }
    }

    var percent by androidx.compose.runtime.mutableStateOf("100")
    var cooked by androidx.compose.runtime.mutableStateOf("")
    var busy by androidx.compose.runtime.mutableStateOf(false)
    var notice by androidx.compose.runtime.mutableStateOf("")
    var mode by androidx.compose.runtime.mutableStateOf(0)
    val ratio get() = (percent.toDoubleOrNull() ?: 0.0) / 100
    fun preview(foods:List<Meal>) {
        if (busy || saving) return
        val raw = importText.trim()
        percent="100"
        cooked=""
        val title = Regex("""^([^：:\n]{1,24})[：:]""").find(raw)
        val dish = title?.groupValues?.get(1)?.trim().orEmpty()
        val local = IngredientParser.parse(raw.drop(title?.value?.length ?: 0), foods).map { it.copy(dish=dish) }
        notice = ""
        val prose = Regex("吃了|做了|用了|喝了|一锅").containsMatchIn(raw)
        if (mode==1 || mode==0 && !prose && local.all { it.total!=null || it.note.contains("适量") }) {
            review(local)
            return
        }
        busy = true
        viewModelScope.launch {
            try {
                val key = settingsRepo.aiApiKey.first()
                require(key.isNotBlank())
                val analyzer = com.example.nutritracker.feature.camera.AiFoodAnalyzer(http, com.google.gson.Gson(),
                    key,settingsRepo.aiBaseUrl.first(),settingsRepo.aiModel.first(),isZh=true)
                val result = analyzer.analyzeText(raw+"\n按整锅列明全部食材，组合菜的每项名称写成菜名|食材名，独立食物只写名称。").getOrThrow()
                val estimates = result.foodItems.filter { it.weightG>0 && it.calories>=0 }.map {
                    val name=it.name.substringAfter('|').trim()
                    IngredientDraft(name,IngredientParser.fmt(it.weightG),IngredientParser.fmt(it.calories),
                        whole=true,note="AI 估算",food=Meal(name=name,proteins100=100*it.protein/it.weightG,
                        fat100=100*it.fat/it.weightG,carbohydrates100=100*it.carbs/it.weightG),
                        dish=dish.ifBlank { it.name.substringBefore('|',"").trim() })
                }
                require(estimates.isNotEmpty())
                if (prose && raw.contains("吃了") && raw.contains("一半")) percent="50"
                review(if (prose) estimates else local.map { row ->
                    val guess=estimates.firstOrNull { it.name==row.name }
                    when {
                        guess==null -> row
                        row.total!=null -> row.copy(dish=row.dish.ifBlank { guess.dish })
                        else -> guess.copy(grams=row.grams.ifBlank { guess.grams },
                            energy=row.energy.ifBlank { guess.energy },whole=if(row.energy.isBlank()) true else row.whole,
                            kj=row.kj,note=row.note+" · AI 估算")
                    }
                })
            } catch (e:kotlinx.coroutines.CancellationException) { throw e }
            catch (_:Exception) {
                notice="AI 未完成，已保留原文和本地结果。返回原文可重试。"
                review(local)
            } finally { busy=false }
        }
    }

    fun reuse(food:Meal) {
        val items=food.parts()
        if(items.isEmpty()) return
        percent="100"
        cooked=""
        review(items.map { IngredientDraft(it.name,IngredientParser.fmt(it.weightG),IngredientParser.fmt(it.calories),
            whole=true,note="历史菜品",dish=food.name,food=Meal(name=it.name, proteins100=it.protein*100/it.weightG.coerceAtLeast(1.0),
            fat100=it.fat*100/it.weightG.coerceAtLeast(1.0),carbohydrates100=it.carbs*100/it.weightG.coerceAtLeast(1.0))) })
    }

    fun saveDraft(type: IntakeType, date: LocalDate, done: () -> Unit) {
        val rows = draft.filter { it.total!=null }
        val fraction=if(draft.any { it.dish.isNotBlank() }) ratio else 1.0
        val weight=cooked.toDoubleOrNull()
        if (saving || rows.isEmpty() || !(fraction>0 && fraction<=1)) return
        val groups=draft.filter { it.dish.isNotBlank() }.groupBy { it.dish.trim() }
        saving = true
        failure = false
        viewModelScope.launch {
            try {
                val stamp = resolveDateTime(date)
                tx.runInTransaction {
                    val foods = mealRepo.getAll().filterNot { it.isArchived }.toMutableList()
                    groups.forEach { (title, parts) ->
                        val meal = dishSnapshot(title,parts,weight.takeIf { groups.size==1 })
                        val id=mealRepo.upsert(meal)
                        intakeRepo.upsert(Intake(mealId=id,intakeType=type,amount=requireNotNull(meal.portionGrams)*fraction,dateTime=stamp))
                    }
                    rows.filter { it.dish.isBlank() }.forEach { row ->
                        val kcal = requireNotNull(row.per100)
                        val name = row.name.trim()
                        val match = foods.firstOrNull { it.foodItemsJson==null && it.name == name && kotlin.math.abs(it.energyKcal100 - kcal) < 0.00001 }
                        val stored = match ?: run {
                            val base = row.food?.takeIf { it.name == name }?.copy(id=0L) ?: Meal(name = name)
                            val food = base.copy(energyKcal100 = kcal, isArchived=row.volume)
                            food.copy(id = mealRepo.upsert(food)).also { foods.add(it) }
                        }
                        intakeRepo.upsert(Intake(mealId = stored.id, intakeType = type,
                            amount = requireNotNull(row.amount), unit=if(row.volume) "ml" else "g", dateTime = stamp))
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = true
                return@launch
            } finally { saving = false }
            draft = emptyList()
            importText = ""
            done()
            NutriTrackerWidgetUpdater.enqueueUpdate(appContext)
        }
    }

    fun deleteIntake(intake: Intake) {
        viewModelScope.launch {
            intakeRepo.deleteById(intake.id)
            NutriTrackerWidgetUpdater.enqueueUpdate(appContext)
        }
    }

    private suspend fun resolveDateTime(date: LocalDate): LocalDateTime {
        val offset = settingsRepo.dayBoundaryMinutes.first()
        val logicalToday = dayBoundaryCalc.currentLogicalDay(offset)
        return if (date == logicalToday) LocalDateTime.now() else date.atTime(12, 0)
    }
}
