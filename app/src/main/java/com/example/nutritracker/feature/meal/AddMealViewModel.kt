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

    data class RecentIntake(val meal: Meal, val amount: Double, val kcal: Double, val unit: String = "g")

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
                    kcal = it.meal.energyKcal100 * it.intake.amount / 100.0,
                    unit = it.intake.unit
                )
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredLibraryMeals: StateFlow<List<Meal>> = combine(
        mealRepo.getLibraryFlow(),
        _searchQuery
    ) { meals, query ->
        val q = query.trim()
        if (q.isEmpty()) emptyList()
        else {
            val terms = FoodReferenceDb.expandAliases(q)
            val personal = meals
                .filter { m -> terms.any { m.name.contains(it, ignoreCase = true) } }
                .sortedWith(
                    compareByDescending<Meal> { it.isFavorite }
                        .thenByDescending { m -> terms.any { m.name.equals(it, ignoreCase = true) } }
                        .thenBy { it.name.length }
                )
            val ref = FoodReferenceDb.search(q, limit = 20)
            val fallback = IngredientParser.pantry.filter { m -> terms.any { m.name.contains(it, ignoreCase = true) } }
            (personal + ref + fallback).distinctBy { it.name }.take(25)
        }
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

    private val _offResults = MutableStateFlow<List<Meal>>(emptyList())
    val offResults: StateFlow<List<Meal>> = _offResults.asStateFlow()

    private val _offLoading = MutableStateFlow(false)
    val offLoading: StateFlow<Boolean> = _offLoading.asStateFlow()

    private val _offError = MutableStateFlow<String?>(null)
    val offError: StateFlow<String?> = _offError.asStateFlow()

    private val _offSearched = MutableStateFlow(false)
    val offSearched: StateFlow<Boolean> = _offSearched.asStateFlow()

    private val _labelAiLoading = MutableStateFlow(false)
    val labelAiLoading: StateFlow<Boolean> = _labelAiLoading.asStateFlow()

    private val _labelAiError = MutableStateFlow<String?>(null)
    val labelAiError: StateFlow<String?> = _labelAiError.asStateFlow()

    fun clearLabelAiError() {
        _labelAiError.value = null
    }

    fun analyzeNutritionLabelImage(
        context: Context,
        uri: Uri,
        onResult: (name: String, canonicalText: String, fallbackMeal: Meal?, isPerMl: Boolean) -> Unit
    ) {
        if (_labelAiLoading.value) return
        _labelAiLoading.value = true
        _labelAiError.value = null
        viewModelScope.launch {
            try {
                val apiKey = settingsRepo.aiApiKey.first().trim()
                val baseUrl = settingsRepo.aiBaseUrl.first().trim()
                val model = settingsRepo.aiModel.first().trim()
                if (apiKey.isBlank() || baseUrl.isBlank() || model.isBlank()) {
                    _labelAiError.value = "请先在「设置」中配置 AI 接口与模型，或手动粘贴营养表"
                    return@launch
                }
                val isZh = LocaleHelper.isChinese(context)
                val analyzer = com.example.nutritracker.feature.camera.AiFoodAnalyzer(
                    http, com.google.gson.Gson(), apiKey, baseUrl, model, isZh = isZh
                )
                val res = analyzer.analyzeNutritionLabel(context, uri)
                res.onSuccess { ai ->
                    onResult(ai.name, ai.toCanonicalLabelText(), ai.toMealPer100(ai.name), ai.isPerMl)
                }.onFailure { err ->
                    _labelAiError.value = err.message ?: "营养表识别失败，请重试"
                }
            } finally {
                _labelAiLoading.value = false
                com.example.nutritracker.util.ImageUtils.cleanupTempFiles(context, listOf(uri))
            }
        }
    }

    private var offSearchJob: kotlinx.coroutines.Job? = null

    fun setSearchQuery(q: String) {
        if (_searchQuery.value != q) {
            offSearchJob?.cancel()
            _offResults.value = emptyList()
            _offError.value = null
            _offLoading.value = false
            _offSearched.value = false
        }
        _searchQuery.value = q
    }

    fun searchOpenFoodFacts() {
        val q = _searchQuery.value.trim()
        if (q.isEmpty()) return
        offSearchJob?.cancel()
        _offLoading.value = true
        _offError.value = null
        _offSearched.value = true
        val digitsOnly = q.all { it.isDigit() } && q.length in 8..14
        offSearchJob = viewModelScope.launch {
            try {
                if (digitsOnly) {
                    val cached = PersonalBarcodes.find(appContext, q)
                    if (cached != null) {
                        _offResults.value = listOf(cached)
                        return@launch
                    }
                    val remote = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        OpenFoodFactsClient.lookupBarcode(http, q)
                    }
                    if (_searchQuery.value.trim() == q) {
                        if (remote != null) {
                            PersonalBarcodes.save(appContext, q, remote)
                            _offResults.value = listOf(remote)
                        } else {
                            _offResults.value = emptyList()
                        }
                    }
                    return@launch
                }
                val items = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    OpenFoodFactsClient.search(http, q)
                }
                if (_searchQuery.value.trim() == q) {
                    _offResults.value = items
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_searchQuery.value.trim() == q) {
                    _offError.value = e.message?.takeIf { it.isNotBlank() } ?: "网络请求失败"
                }
            } finally {
                if (_searchQuery.value.trim() == q) {
                    _offLoading.value = false
                }
            }
        }
    }

    fun saveLabelFood(meal: Meal, barcode: String?, onResult: (Meal?, Boolean) -> Unit) {
        viewModelScope.launch {
            val stored = try {
                mealRepo.ensureStored(meal)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                onResult(null, false)
                return@launch
            }
            val bound = try {
                if (!barcode.isNullOrBlank()) PersonalBarcodes.save(appContext, barcode, stored)
                true
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            onResult(stored, bound)
        }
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

    suspend fun saveCustomFood(meal: Meal): Result<Meal> = aiAnalysisManager.saveCustomFood(meal)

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

    fun quickAddIntake(
        meal: Meal,
        amount: Double,
        intakeType: IntakeType,
        date: LocalDate,
        unit: String = "g"
    ) {
        if (amount <= 0.0) return
        viewModelScope.launch {
            val dateTime = resolveDateTime(date)
            val storedId = mealRepo.ensureStored(meal).id
            intakeRepo.upsert(
                Intake(
                    mealId = storedId,
                    intakeType = intakeType,
                    amount = amount,
                    unit = unit,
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
    private val _templatePrefs = MutableStateFlow<Map<String, DishTemplateEntry>>(
        run {
            DishTemplates.load(appContext)
            DishTemplates.snapshot()
        }
    )

    private val recentMonthIntakes = combine(
        _date,
        settingsRepo.dayBoundaryMinutes
    ) { date, offset ->
        date to offset
    }.flatMapLatest { (date, offset) ->
        intakeRepo.getWithMealByLogicalDayRangeFlow(
            startDate = date.minusDays(30),
            endDateInclusive = date,
            offsetMinutes = offset
        )
    }

    val allDishTemplates: StateFlow<List<DishTemplateItem>> = combine(
        mealRepo.getAllFlow(),
        recentMonthIntakes,
        _intakeType,
        _date,
        _templatePrefs
    ) { meals, intakes, currentType, today, prefs ->
        val rankedAll = rankRecentDishes(meals, intakes, currentType, today, prefs = prefs, includeHidden = true)
        rankedAll.map { meal ->
            val pref = prefs[meal.name]
            DishTemplateItem(
                meal = meal,
                displayName = pref?.displayName() ?: meal.name,
                pinned = pref?.pinned == true,
                hidden = pref?.hidden == true
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pastDishes: Flow<List<Meal>> = allDishTemplates.map { list ->
        list.filterNot { it.hidden }.map { it.meal }
    }

    fun toggleDishPin(dishName: String) {
        _templatePrefs.value = DishTemplates.togglePin(appContext, dishName)
    }

    fun toggleDishHidden(dishName: String) {
        _templatePrefs.value = DishTemplates.toggleHidden(appContext, dishName)
    }

    fun renameDishTemplate(dishName: String, newAlias: String) {
        _templatePrefs.value = DishTemplates.setAlias(appContext, dishName, newAlias)
    }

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
        val parsed = IngredientParser.parseStructured(raw, foods)
        val dish = parsed.dishName
        val local = parsed.rows
        notice = ""
        val prose = Regex("吃了|做了|用了|喝了|一锅|半份|一半|搭配|配了|加了|炒了|煮了|炖了|烤了").containsMatchIn(raw)
        val localComplete = local.isNotEmpty() && local.all {
            it.total != null || it.note.contains("适量") || it.note.contains("若干") || it.note.contains("少许")
        }
        if (mode==1 || (mode==0 && !prose && localComplete)) {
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
                val result = analyzer.analyzeIngredientList(raw, explicitDish = dish).getOrThrow()
                val rawEstimates = result.foodItems.filter { it.weightG>0 && it.calories>=0 }.map {
                    val name=it.name.substringAfter('|').trim()
                    val aiDish = it.dish?.trim().orEmpty().ifBlank { it.name.substringBefore('|', "").trim() }
                    val resolvedDish = dish.ifBlank { aiDish }
                    val factor = 100.0 / it.weightG
                    val kcal100 = it.calories * factor
                    val usePer100 = kcal100.isFinite() && kcal100 in 0.0..1000.0
                    val energyStr = if (usePer100) {
                        IngredientParser.fmt(kotlin.math.round(kcal100 * 10.0) / 10.0)
                    } else {
                        IngredientParser.fmt(it.calories)
                    }
                    IngredientDraft(
                        name = name,
                        grams = IngredientParser.fmt(it.weightG),
                        energy = energyStr,
                        whole = !usePer100,
                        note = "AI 估算",
                        food = Meal(
                            name = name,
                            energyKcal100 = if (kcal100.isFinite()) kcal100 else 0.0,
                            proteins100 = it.protein * factor,
                            fat100 = it.fat * factor,
                            carbohydrates100 = it.carbs * factor,
                            fiber100 = it.fiberG?.times(factor),
                            sugars100 = it.sugarsG?.times(factor),
                            saturatedFat100 = it.saturatedFatG?.times(factor),
                            sodium100 = it.sodiumMg?.times(factor),
                            cholesterol100 = it.cholesterolMg?.times(factor)
                        ),
                        dish = resolvedDish
                    )
                }
                require(rawEstimates.isNotEmpty())
                if (Regex("吃了?一半|只吃一半|吃了一半|吃了1/2").containsMatchIn(raw)) percent="50"

                // Protect explicit user nutrition labels & known local weights from AI overrides.
                val cleanLocal = local.filter { it.name.isNotBlank() && !it.name.contains("(") && !it.name.contains(")") }
                val merged = rawEstimates.map { est ->
                    val match = cleanLocal.firstOrNull {
                        it.name == est.name || it.name.contains(est.name) || est.name.contains(it.name)
                    }
                    when {
                        match != null && match.total != null && (match.note.contains("输入标注") || match.note.contains("个人食物库") || match.note.contains("参考估算")) -> {
                            match.copy(
                                dish = match.dish.ifBlank { est.dish },
                                food = match.food ?: est.food
                            )
                        }
                        match != null && match.volume && match.grams.isBlank() -> {
                            val volHint = match.note.substringBefore(" ·").trim()
                            est.copy(
                                dish = match.dish.ifBlank { est.dish },
                                note = if (volHint.isNotBlank()) "$volHint · AI 估算" else "AI 估算"
                            )
                        }
                        else -> est
                    }
                }
                // Preserve any local-only "适量" / explicit-label items if AI skipped them in a non-prose list.
                val extraLocal = if (!prose && parsed.isStructured.not() && mode == 0) {
                    cleanLocal.filter { l ->
                        (l.note.contains("输入标注") || l.note.contains("适量") || l.note.contains("若干") || l.note.contains("少许")) &&
                            merged.none { m -> m.name == l.name || m.name.contains(l.name) || l.name.contains(m.name) }
                    }.map { l ->
                        val fallbackDish = dish.ifBlank {
                            val dishes = merged.map { it.dish }.filter { it.isNotBlank() }.distinct()
                            if (dishes.size == 1 && merged.count { it.dish.isNotBlank() } >= merged.size - 1) dishes.first() else ""
                        }
                        l.copy(dish = l.dish.ifBlank { fallbackDish })
                    }
                } else emptyList()

                review(merged + extraLocal)
            } catch (e:kotlinx.coroutines.CancellationException) { throw e }
            catch (e:Exception) {
                notice="AI 未完成（${e.message?.take(40) ?: "请检查网络或配置"}），已保留原文和本地结果。"
                review(local)
            } finally { busy=false }
        }
    }

    fun reuse(food:Meal) {
        val (restoredRows, restoredCooked) = draftsFromDish(food)
        if (restoredRows.isEmpty()) return
        val alias = _templatePrefs.value[food.name]?.alias?.trim()?.takeIf { it.isNotEmpty() }
        val finalRows = if (alias != null) restoredRows.map { it.copy(dish = alias) } else restoredRows
        percent = "100"
        cooked = restoredCooked
        review(finalRows)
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
                    trackedDayRepo.saveGoalSnapshot(date, 0.0, 0.0, 0.0, 0.0)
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

    companion object {
        fun draftsFromDish(food: Meal): Pair<List<IngredientDraft>, String> {
            val items = food.parts()
            if (items.isEmpty()) return emptyList<IngredientDraft>() to ""
            val cookedText = if (food.portionLabel == "成品" && (food.portionGrams ?: 0.0) > 0.0) {
                IngredientParser.fmt(food.portionGrams!!)
            } else ""
            val rows = items.map { item ->
                if (item.weightG <= 0.0 || !item.weightG.isFinite()) {
                    val cleanName = item.name.substringBefore("（未计").ifBlank { item.name }
                    val hint = if (item.name.contains("（未计")) {
                        item.name.substringAfter("（未计")
                            .removePrefix(" · ")
                            .removePrefix("·")
                            .removeSuffix("）")
                            .trim()
                            .ifBlank { "未计入" }
                    } else "请补克重"
                    IngredientDraft(
                        name = cleanName,
                        grams = "",
                        energy = "",
                        whole = false,
                        note = hint,
                        dish = food.name
                    )
                } else {
                    val factor = 100.0 / item.weightG
                    val kcal100 = item.calories * factor
                    val usePer100 = kcal100.isFinite() && kcal100 in 0.0..1000.0
                    val energyStr = if (usePer100) {
                        IngredientParser.fmt(kotlin.math.round(kcal100 * 10.0) / 10.0)
                    } else {
                        IngredientParser.fmt(item.calories)
                    }
                    IngredientDraft(
                        name = item.name,
                        grams = IngredientParser.fmt(item.weightG),
                        energy = energyStr,
                        whole = !usePer100,
                        note = "历史菜品",
                        dish = food.name,
                        food = Meal(
                            name = item.name,
                            energyKcal100 = if (kcal100.isFinite()) kcal100 else 0.0,
                            proteins100 = item.protein * factor,
                            fat100 = item.fat * factor,
                            carbohydrates100 = item.carbs * factor,
                            fiber100 = item.fiberG?.times(factor),
                            sugars100 = item.sugarsG?.times(factor),
                            saturatedFat100 = item.saturatedFatG?.times(factor),
                            sodium100 = item.sodiumMg?.times(factor),
                            cholesterol100 = item.cholesterolMg?.times(factor)
                        )
                    )
                }
            }
            return rows to cookedText
        }

        fun rankRecentDishes(
            meals: List<Meal>,
            recentIntakes: List<IntakeWithMeal>,
            currentType: IntakeType,
            referenceDate: LocalDate,
            prefs: Map<String, DishTemplateEntry> = emptyMap(),
            includeHidden: Boolean = false
        ): List<Meal> {
            val candidates = meals
                .filter {
                    !it.isArchived &&
                        it.source == MealSource.RECIPE &&
                        it.foodItemsJson != null &&
                        it.portionLabel in listOf("整份", "成品") &&
                        (includeHidden || prefs[it.name]?.hidden != true)
                }
                .sortedByDescending { it.id }
                .distinctBy { it.name }

            if (candidates.isEmpty()) return emptyList()

            data class Stats(
                val count: Int,
                val sameTypeCount: Int,
                val lastDateTime: LocalDateTime
            )

            val statsByName = recentIntakes
                .groupBy { it.meal.name }
                .mapValues { (_, list) ->
                    Stats(
                        count = list.size,
                        sameTypeCount = list.count { it.intake.intakeType == currentType },
                        lastDateTime = list.maxOf { it.intake.dateTime }
                    )
                }

            return candidates.sortedWith(
                compareByDescending<Meal> { prefs[it.name]?.pinned == true }
                    .thenByDescending { meal ->
                        val stats = statsByName[meal.name] ?: return@thenByDescending 0.0
                        val daysAgo = java.time.temporal.ChronoUnit.DAYS
                            .between(stats.lastDateTime.toLocalDate(), referenceDate)
                            .coerceAtLeast(0L)
                        val recencyBonus = 3.0 / (1.0 + daysAgo / 7.0)
                        stats.count * 2.0 + stats.sameTypeCount * 1.5 + recencyBonus
                    }
                    .thenByDescending { statsByName[it.name]?.lastDateTime ?: LocalDateTime.MIN }
                    .thenByDescending { it.id }
            )
        }
    }
}
