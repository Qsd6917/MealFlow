package com.example.nutritracker.feature.meal

import android.content.Context
import androidx.compose.runtime.*
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nutritracker.data.entity.*
import com.example.nutritracker.data.repository.*
import com.example.nutritracker.feature.camera.NutritionResult
import com.example.nutritracker.util.DayBoundaryCalc
import com.example.nutritracker.util.LocaleHelper
import com.example.nutritracker.util.UnitCalc
import com.example.nutritracker.widget.NutriTrackerWidgetUpdater
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject

data class EditableFoodItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val weightG: String,
    val calories: String,
    val carbs: String,
    val protein: String,
    val fat: String,
    val kcalPer100: Double = 0.0,
    val carbsPer100: Double = 0.0,
    val proteinPer100: Double = 0.0,
    val fatPer100: Double = 0.0,
    val sourceItem: NutritionResult.FoodItem? = null
) {
    fun toFoodItem(unnamed: String): NutritionResult.FoodItem {
        val base = sourceItem ?: NutritionResult.FoodItem()
        val weight = weightG.toDoubleOrNull() ?: 0.0
        val scale = base.weightG.takeIf { it > 0 }?.let { weight / it } ?: 1.0
        return base.copy(
            name = name.ifBlank { unnamed }, weightG = weight,
            calories = calories.toDoubleOrNull() ?: 0.0, carbs = carbs.toDoubleOrNull() ?: 0.0,
            protein = protein.toDoubleOrNull() ?: 0.0, fat = fat.toDoubleOrNull() ?: 0.0,
            fiberG = base.fiberG?.times(scale), sugarsG = base.sugarsG?.times(scale),
            saturatedFatG = base.saturatedFatG?.times(scale), sodiumMg = base.sodiumMg?.times(scale),
            cholesterolMg = base.cholesterolMg?.times(scale)
        )
    }

    fun scaleToWeight(newWeightText: String): EditableFoodItem {
        val newW = newWeightText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
            ?: return copy(weightG = newWeightText)
        val factor = newW / 100.0
        return copy(
            weightG = newWeightText,
            calories = UnitCalc.formatDecimal(kcalPer100 * factor, 1),
            carbs = UnitCalc.formatDecimal(carbsPer100 * factor, 1),
            protein = UnitCalc.formatDecimal(proteinPer100 * factor, 1),
            fat = UnitCalc.formatDecimal(fatPer100 * factor, 1)
        )
    }

    fun withUpdatedCalories(newText: String): EditableFoodItem {
        val v = newText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
        val w = weightG.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        return copy(
            calories = newText,
            kcalPer100 = if (v != null && w != null) v * 100.0 / w else kcalPer100
        )
    }

    fun withUpdatedCarbs(newText: String): EditableFoodItem {
        val v = newText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
        val w = weightG.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        return copy(
            carbs = newText,
            carbsPer100 = if (v != null && w != null) v * 100.0 / w else carbsPer100
        )
    }

    fun withUpdatedProtein(newText: String): EditableFoodItem {
        val v = newText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
        val w = weightG.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        return copy(
            protein = newText,
            proteinPer100 = if (v != null && w != null) v * 100.0 / w else proteinPer100
        )
    }

    fun withUpdatedFat(newText: String): EditableFoodItem {
        val v = newText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
        val w = weightG.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
        return copy(
            fat = newText,
            fatPer100 = if (v != null && w != null) v * 100.0 / w else fatPer100
        )
    }

    fun withMealReference(meal: Meal): EditableFoodItem {
        val w = weightG.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: 100.0
        val factor = w / 100.0
        return copy(
            name = meal.name,
            weightG = w.editableGrams(),
            sourceItem = IngredientParser.foodItemFromMeal(meal, 100.0, sourceItem?.dish),
            calories = UnitCalc.formatDecimal(meal.energyKcal100 * factor, 1),
            carbs = UnitCalc.formatDecimal(meal.carbohydrates100 * factor, 1),
            protein = UnitCalc.formatDecimal(meal.proteins100 * factor, 1),
            fat = UnitCalc.formatDecimal(meal.fat100 * factor, 1),
            kcalPer100 = meal.energyKcal100,
            carbsPer100 = meal.carbohydrates100,
            proteinPer100 = meal.proteins100,
            fatPer100 = meal.fat100
        )
    }
}

data class MealEditState(
    val name: String = "",
    val amountStr: String = "100",
    val energyStr: String = "",
    val carbsStr: String = "",
    val fatStr: String = "",
    val proteinStr: String = "",
    val sugarsStr: String = "",
    val satFatStr: String = "",
    val fiberStr: String = "",
    val sodiumStr: String = "",
    val cholesterolStr: String = "",
    val portionLabel: String = "",
    val portionGramsStr: String = "",
    val isFavorite: Boolean = false
)

internal fun Double.editableGrams(): String =
    java.math.BigDecimal.valueOf(this).stripTrailingZeros().toPlainString()

internal fun MealEditState.sameDefinitionAs(initial: MealEditState): Boolean =
    copy(amountStr = initial.amountStr) == initial

// A recipe stores the finished dish weight (or 100 for a percentage), not raw ingredient grams.
internal fun MealEditState.withIngredients(
    items: List<NutritionResult.FoodItem>, fixedBasis: Double?, useKj: Boolean,
    independentAmount: Boolean = fixedBasis != null
): MealEditState {
    val weight = fixedBasis ?: items.sumOf { it.weightG }
    val scale = if (weight > 0 && weight.isFinite()) 100.0 / weight else 0.0
    val kcal = items.sumOf { it.calories } * scale
    fun field(value: Double) = if (value.isFinite()) UnitCalc.formatDecimal(value, 6)
        .trimEnd('0').trimEnd('.') else value.toString()
    fun optional(old: String, get: (NutritionResult.FoodItem) -> Double?) =
        items.mapNotNull(get).takeIf { it.isNotEmpty() }?.let { field(it.sum() * scale) } ?: old
    return copy(
        amountStr = if (independentAmount) amountStr else field(weight),
        energyStr = field(if (useKj) UnitCalc.kcalToKj(kcal) else kcal),
        carbsStr = field(items.sumOf { it.carbs } * scale),
        proteinStr = field(items.sumOf { it.protein } * scale),
        fatStr = field(items.sumOf { it.fat } * scale),
        fiberStr = optional(fiberStr) { it.fiberG }, sugarsStr = optional(sugarsStr) { it.sugarsG },
        satFatStr = optional(satFatStr) { it.saturatedFatG }, sodiumStr = optional(sodiumStr) { it.sodiumMg },
        cholesterolStr = optional(cholesterolStr) { it.cholesterolMg }
    )
}

@HiltViewModel
class MealEditViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    savedStateHandle: SavedStateHandle,
    private val mealRepo: MealRepository,
    private val intakeRepo: IntakeRepository,
    private val trackedDayRepo: TrackedDayRepository,
    private val settingsRepo: SettingsRepository,
    private val dayBoundaryCalc: DayBoundaryCalc,
    private val transactions: com.example.nutritracker.data.repository.DatabaseTransactionRunner,
    private val gson: Gson
) : ViewModel() {

    private val intakeId: Long = savedStateHandle["intakeId"] ?: -1L
    private val mealId: Long = savedStateHandle["mealId"] ?: -1L
    private val intakeTypeId: Int = savedStateHandle["intakeTypeId"] ?: 0
    private val dateEpochDay: Long = savedStateHandle["date"] ?: LocalDate.now().toEpochDay()

    val isTemplateOnlyEdit: Boolean = intakeId <= 0 && mealId > 0
    val isEditing: Boolean = intakeId > 0 || mealId > 0

    val useKj: StateFlow<Boolean> = settingsRepo.useKj
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val foodLibrary: StateFlow<List<Meal>> = mealRepo.getLibraryFlow()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var selectedDate by mutableStateOf(LocalDate.ofEpochDay(dateEpochDay))
        private set

    var state by mutableStateOf(MealEditState())
        private set

    var intakeType by mutableStateOf(IntakeType.entries.getOrElse(intakeTypeId) { IntakeType.BREAKFAST })

    var sharedIntakeCount by mutableIntStateOf(0)
        private set

    /**
     * When editing an intake entry, default to NOT overwriting the food library template.
     */
    var syncToLibrary by mutableStateOf(false)

    var energyIsKj by mutableStateOf(false)
        private set

    var inputPerServing by mutableStateOf(false)
        private set

    var isSaving by mutableStateOf(false)
        private set

    var isSaveCompleted by mutableStateOf(false)
        private set

    var validationError by mutableStateOf<String?>(null)
        private set

    val foodItems = mutableStateListOf<EditableFoodItem>()

    private var initialState: MealEditState? = null
    private var initialItems = emptyList<EditableFoodItem>()
    private var loadedMeal by mutableStateOf<Meal?>(null)
    val recipeBasis: Double?
        get() = loadedMeal?.batchWeight()
    var independentAmount by mutableStateOf(false)
        private set
    val amountUnit: String get() = loadedIntake?.unit ?: "g"
    val percentageServing: Boolean
        get() = recipeBasis == 100.0 && loadedMeal?.portionLabel == "整份"
    private var loadedIntake: Intake? = null

    init {
        if (isEditing) {
            viewModelScope.launch {
                val intakeWithMeal = if (intakeId > 0) intakeRepo.getWithMealById(intakeId) else null
                val intake = intakeWithMeal?.intake
                val meal = if (isTemplateOnlyEdit) mealRepo.getById(mealId) else intakeWithMeal?.meal
                if (meal == null || (intakeId > 0 && intake == null)) {
                    validationError = LocaleHelper.tr(LocaleHelper.isChinese(appContext),
                        "记录已不存在，请返回刷新", "Record no longer exists. Go back and refresh.")
                    return@launch
                }

                loadedMeal = meal
                loadedIntake = intake

                run {
                    val count = intakeRepo.countByMealId(meal.id)
                    sharedIntakeCount = count
                    syncToLibrary = false

                    meal.foodItemsJson?.let { json ->
                        try {
                            val itemsType = object : TypeToken<List<NutritionResult.FoodItem>>() {}.type
                            val parsedItems: List<NutritionResult.FoodItem> = gson.fromJson(json, itemsType)
                            parsedItems.forEach { item ->
                                val baseW = item.weightG.takeIf { it > 0.0 } ?: 100.0
                                val per100 = 100.0 / baseW
                                foodItems.add(
                                    EditableFoodItem(
                                        sourceItem = item,
                                        name = item.name,
                                        weightG = item.weightG.editableGrams(),
                                        calories = item.calories.editableGrams(),
                                        carbs = item.carbs.editableGrams(),
                                        protein = item.protein.editableGrams(),
                                        fat = item.fat.editableGrams(),
                                        kcalPer100 = item.calories * per100,
                                        carbsPer100 = item.carbs * per100,
                                        proteinPer100 = item.protein * per100,
                                        fatPer100 = item.fat * per100
                                    )
                                )
                            }
                        } catch (_: Exception) {
                        }
                    }

                    state = MealEditState(
                        name = meal.name,
                        amountStr = intake?.amount?.let { it.editableGrams() }
                            ?: meal.portionGrams?.let { it.editableGrams() }
                            ?: "100",
                        energyStr = UnitCalc.formatDecimal(meal.energyKcal100, 1),
                        carbsStr = UnitCalc.formatDecimal(meal.carbohydrates100, 1),
                        fatStr = UnitCalc.formatDecimal(meal.fat100, 1),
                        proteinStr = UnitCalc.formatDecimal(meal.proteins100, 1),
                        sugarsStr = meal.sugars100?.let { UnitCalc.formatDecimal(it, 1) } ?: "",
                        satFatStr = meal.saturatedFat100?.let { UnitCalc.formatDecimal(it, 1) } ?: "",
                        fiberStr = meal.fiber100?.let { UnitCalc.formatDecimal(it, 1) } ?: "",
                        sodiumStr = meal.sodium100?.let { UnitCalc.formatDecimal(it, 1) } ?: "",
                        cholesterolStr = meal.cholesterol100?.let { UnitCalc.formatDecimal(it, 1) } ?: "",
                        portionLabel = meal.portionLabel ?: "",
                        portionGramsStr = meal.portionGrams?.let { it.editableGrams() } ?: "",
                        isFavorite = meal.isFavorite
                    )


                    initialState = state
                    initialItems = foodItems.toList()
                    val rawWeight = initialItems.sumOf { it.sourceItem?.weightG ?: 0.0 }
                    independentAmount = recipeBasis != null || (intake != null && rawWeight > 0 &&
                        kotlin.math.abs(intake.amount - rawWeight) > 0.000001)
                    intake?.let {
                        intakeType = it.intakeType
                        val offset = settingsRepo.dayBoundaryMinutes.first()
                        selectedDate = dayBoundaryCalc.logicalDayOf(it.dateTime, offset)
                    }
                }
            }
        }
    }

    fun clearValidationError() { validationError = null }
    fun updateDate(date: LocalDate) { selectedDate = date }
    fun updateName(v: String) { state = state.copy(name = v) }
    fun updateAmount(v: String) { if (foodItems.isEmpty() || independentAmount) state = state.copy(amountStr = v) }
    fun updateEnergy(v: String) { if (foodItems.isEmpty()) state = state.copy(energyStr = v) }
    fun updateCarbs(v: String) { if (foodItems.isEmpty()) state = state.copy(carbsStr = v) }
    fun updateFat(v: String) { if (foodItems.isEmpty()) state = state.copy(fatStr = v) }
    fun updateProtein(v: String) { if (foodItems.isEmpty()) state = state.copy(proteinStr = v) }
    fun updateSugars(v: String) { state = state.copy(sugarsStr = v) }
    fun updateSatFat(v: String) { state = state.copy(satFatStr = v) }
    fun updateFiber(v: String) { state = state.copy(fiberStr = v) }
    fun updateSodium(v: String) { state = state.copy(sodiumStr = v) }
    fun updateCholesterol(v: String) { state = state.copy(cholesterolStr = v) }
    fun updatePortionLabel(v: String) { state = state.copy(portionLabel = v) }
    fun updatePortionGrams(v: String) { state = state.copy(portionGramsStr = v) }
    fun toggleFavorite() { state = state.copy(isFavorite = !state.isFavorite) }

    fun toggleEnergyUnit() {
        val nextKj = !energyIsKj
        val raw = state.energyStr.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
        val converted = raw?.let {
            val v = if (nextKj) UnitCalc.kcalToKj(it) else UnitCalc.kjToKcal(it)
            UnitCalc.formatDecimal(v, 1)
        } ?: state.energyStr
        energyIsKj = nextKj
        state = state.copy(energyStr = converted)
    }

    fun toggleInputBasis() {
        if (foodItems.isNotEmpty()) return
        val amount = state.amountStr.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: return
        val nextPerServing = !inputPerServing
        val factor = if (nextPerServing) amount / 100.0 else 100.0 / amount
        fun scaleStr(s: String): String {
            val v = s.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: return s
            return UnitCalc.formatDecimal(v * factor, 1)
        }
        inputPerServing = nextPerServing
        state = state.copy(
            energyStr = scaleStr(state.energyStr),
            carbsStr = scaleStr(state.carbsStr),
            fatStr = scaleStr(state.fatStr),
            proteinStr = scaleStr(state.proteinStr)
        )
    }

    fun addFoodItem() {
        val defaultName = LocaleHelper.tr(LocaleHelper.isChinese(appContext), "新食物", "New item")
        foodItems.add(EditableFoodItem(name = defaultName, weightG = "100", calories = "0", carbs = "0", protein = "0", fat = "0"))
        recalculateTotals()
    }

    fun removeFoodItem(id: String) {
        foodItems.removeAll { it.id == id }
        recalculateTotals()
    }

    fun updateFoodItem(id: String, update: (EditableFoodItem) -> EditableFoodItem) {
        val idx = foodItems.indexOfFirst { it.id == id }
        if (idx != -1) {
            foodItems[idx] = update(foodItems[idx])
            recalculateTotals()
        }
    }

    private fun recalculateTotals() {
        if (foodItems.isEmpty()) {
            state = state.copy(energyStr = "", carbsStr = "", fatStr = "", proteinStr = "",
                fiberStr = "", sugarsStr = "", satFatStr = "", sodiumStr = "", cholesterolStr = "")
            return
        }
        inputPerServing = false
        state = state.withIngredients(foodItems.map { it.toFoodItem("") }, recipeBasis, energyIsKj, independentAmount)
    }

    /** Normalized per-100g values (kcal/g) regardless of active display unit or basis toggle. */
    fun normalizedPer100(): Triple<Double, Double, Double>? {
        val rawKcal = state.energyStr.toDoubleOrNull() ?: 0.0
        val energyInKcal = if (energyIsKj) UnitCalc.kjToKcal(rawKcal) else rawKcal
        val basisFactor = if (inputPerServing && foodItems.isEmpty()) {
            val amt = state.amountStr.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
            100.0 / amt
        } else 1.0
        return Triple(energyInKcal * basisFactor, (state.carbsStr.toDoubleOrNull() ?: 0.0) * basisFactor, (state.fatStr.toDoubleOrNull() ?: 0.0) * basisFactor)
    }

    fun displayTotalKcal(): Double {
        val rawEnergy = state.energyStr.toDoubleOrNull() ?: 0.0
        val energyInKcal = if (energyIsKj) UnitCalc.kjToKcal(rawEnergy) else rawEnergy
        return if (inputPerServing && foodItems.isEmpty()) {
            energyInKcal
        } else {
            val amount = if (isTemplateOnlyEdit) 100.0 else (state.amountStr.toDoubleOrNull() ?: 100.0)
            energyInKcal * (amount / 100.0)
        }
    }

    fun displayTotalMacros(): Triple<Double, Double, Double> {
        val carbs = state.carbsStr.toDoubleOrNull() ?: 0.0
        val fat = state.fatStr.toDoubleOrNull() ?: 0.0
        val protein = state.proteinStr.toDoubleOrNull() ?: 0.0
        return if (inputPerServing && foodItems.isEmpty()) {
            Triple(carbs, fat, protein)
        } else {
            val amount = if (isTemplateOnlyEdit) 100.0 else (state.amountStr.toDoubleOrNull() ?: 100.0)
            val factor = amount / 100.0
            Triple(carbs * factor, fat * factor, protein * factor)
        }
    }

    private fun buildMealEntity(targetMealId: Long, forceArchived: Boolean? = null): Meal? {
        val isZh = LocaleHelper.isChinese(appContext)
        if (state.name.isBlank()) {
            validationError = LocaleHelper.tr(isZh, "请输入食物名称", "Please enter a food name")
            return null
        }

        val basisFactor = if (inputPerServing && foodItems.isEmpty()) {
            val amt = state.amountStr.toDoubleOrNull()?.takeIf { it > 0.0 }
            if (amt == null) {
                validationError = LocaleHelper.tr(isZh, "按整份计算时请先填写大于 0 的食用份量", "Enter serving weight > 0g first")
                return null
            }
            100.0 / amt
        } else 1.0

        val rawEnergy = state.energyStr.toDoubleOrNull() ?: 0.0
        val energyKcal = if (energyIsKj) UnitCalc.kjToKcal(rawEnergy) else rawEnergy
        val energy = energyKcal * basisFactor
        val carbs = (state.carbsStr.toDoubleOrNull() ?: 0.0) * basisFactor
        val fat = (state.fatStr.toDoubleOrNull() ?: 0.0) * basisFactor
        val protein = (state.proteinStr.toDoubleOrNull() ?: 0.0) * basisFactor

        val values = listOf(state.energyStr, state.carbsStr, state.fatStr, state.proteinStr,
            state.sugarsStr, state.satFatStr, state.fiberStr, state.sodiumStr, state.cholesterolStr,
            state.portionGramsStr) + foodItems.flatMap { listOf(it.weightG, it.calories, it.carbs, it.protein, it.fat) }
        if (values.any { text -> text.isNotBlank() && text.toDoubleOrNull()?.let { it.isFinite() && it >= 0 } != true } ||
            listOf(energy, carbs, fat, protein).any { !it.isFinite() } ||
            foodItems.any { it.weightG.isBlank() } ||
            (foodItems.isNotEmpty() && foodItems.none { (it.weightG.toDoubleOrNull() ?: 0.0) > 0.0 })) {
            validationError = LocaleHelper.tr(isZh, "请检查重量和营养数值", "Check weights and nutrient values")
            return null
        }

        val original = loadedMeal
        val newFoodItemsJson = when {
            foodItems == initialItems -> original?.foodItemsJson
            foodItems.isEmpty() -> null
            else -> {
                val unnamed = LocaleHelper.tr(isZh, "未命名", "Unnamed")
                gson.toJson(foodItems.map { it.toFoodItem(unnamed) })
            }
        }
        return Meal(
            id = targetMealId,
            name = state.name.trim(),
            localImagePath = original?.localImagePath,
            source = original?.source ?: MealSource.MANUAL,
            energyKcal100 = energy,
            carbohydrates100 = carbs,
            fat100 = fat,
            proteins100 = protein,
            sugars100 = state.sugarsStr.toDoubleOrNull()?.coerceAtLeast(0.0),
            saturatedFat100 = state.satFatStr.toDoubleOrNull()?.coerceAtLeast(0.0),
            fiber100 = state.fiberStr.toDoubleOrNull()?.coerceAtLeast(0.0),
            sodium100 = state.sodiumStr.toDoubleOrNull()?.coerceAtLeast(0.0),
            cholesterol100 = state.cholesterolStr.toDoubleOrNull()?.coerceAtLeast(0.0),
            portionLabel = state.portionLabel.trim().takeIf { it.isNotEmpty() },
            portionGrams = state.portionGramsStr.toDoubleOrNull()?.takeIf { it > 0 },
            isFavorite = state.isFavorite,
            isArchived = forceArchived ?: (original?.isArchived ?: false),
            foodItemsJson = newFoodItemsJson
        )
    }

    private fun sameDouble(a: Double?, b: Double?): Boolean {
        if (a == null && b == null) return true
        if (a == null || b == null) return false
        return kotlin.math.abs(a - b) < 0.05
    }

    private fun mealDefinitionChanged(original: Meal, candidate: Meal): Boolean {
        return original.name != candidate.name ||
            !sameDouble(original.energyKcal100, candidate.energyKcal100) ||
            !sameDouble(original.carbohydrates100, candidate.carbohydrates100) ||
            !sameDouble(original.fat100, candidate.fat100) ||
            !sameDouble(original.proteins100, candidate.proteins100) ||
            !sameDouble(original.sugars100, candidate.sugars100) ||
            !sameDouble(original.saturatedFat100, candidate.saturatedFat100) ||
            !sameDouble(original.fiber100, candidate.fiber100) ||
            !sameDouble(original.sodium100, candidate.sodium100) ||
            !sameDouble(original.cholesterol100, candidate.cholesterol100) ||
            original.portionLabel != candidate.portionLabel ||
            !sameDouble(original.portionGrams, candidate.portionGrams) ||
            original.foodItemsJson != candidate.foodItemsJson ||
            original.isFavorite != candidate.isFavorite
    }

    fun save() = saveIntake()

    fun saveIntake() {
        val isZh = LocaleHelper.isChinese(appContext)
        if (isSaving || isSaveCompleted || (isEditing && initialState == null)) return
        val amount = state.amountStr.toDoubleOrNull()?.takeIf { it.isFinite() }
        if (!isTemplateOnlyEdit && (amount == null || amount <= 0.0)) {
            validationError = LocaleHelper.tr(isZh, "请输入大于 0 的食用份量 (g)", "Please enter serving size > 0g")
            return
        }

        val originalMeal = loadedMeal
        val originalIntake = loadedIntake
        val date = selectedDate
        val type = intakeType
        val sync = syncToLibrary
        // Display rounding and JSON serialization must not redefine an unchanged meal.
        val unchanged = initialState?.let { state.sameDefinitionAs(it) } == true &&
            foodItems == initialItems && !inputPerServing && !energyIsKj
        val previewMeal = try {
            if (unchanged && originalMeal != null) originalMeal
            else buildMealEntity(originalMeal?.id ?: mealId) ?: return
        } catch (_: IllegalArgumentException) {
            validationError = LocaleHelper.tr(isZh, "请检查营养数值", "Check nutrient values")
            return
        }

        viewModelScope.launch {
            isSaving = true
            try {
                val offset = settingsRepo.dayBoundaryMinutes.first()
                transactions.runInTransaction {
                    val conflict = LocaleHelper.tr(isZh, "记录已变更，请返回刷新", "Record changed. Go back and refresh.")
                    if (originalIntake != null) {
                        check(intakeRepo.getById(intakeId) == originalIntake) { conflict }
                    }
                    if (originalMeal != null) {
                        check(mealRepo.getById(originalMeal.id) == originalMeal) { conflict }
                    }
                    if (isTemplateOnlyEdit) {
                        mealRepo.upsert(previewMeal)
                    } else if (originalIntake != null && originalMeal != null) {
                        val defChanged = mealDefinitionChanged(originalMeal, previewMeal)
                        val savedMealId = when {
                            !defChanged -> originalMeal.id
                            sync -> mealRepo.upsert(previewMeal.copy(id = originalMeal.id))
                            else -> mealRepo.upsert(previewMeal.copy(id = 0L, isArchived = true))
                        }
                        val oldIntake = originalIntake
                        val oldLogicalDay = dayBoundaryCalc.logicalDayOf(oldIntake.dateTime, offset)
                        val newDateTime = if (date == oldLogicalDay) {
                            oldIntake.dateTime
                        } else {
                            val logicalToday = dayBoundaryCalc.currentLogicalDay(offset)
                            if (date == logicalToday) LocalDateTime.now() else date.atTime(12, 0)
                        }
                        intakeRepo.upsert(
                            oldIntake.copy(
                                mealId = savedMealId,
                                intakeType = type,
                                amount = amount!!,
                                dateTime = newDateTime
                            )
                        )
                        trackedDayRepo.saveGoalSnapshot(date, 0.0, 0.0, 0.0, 0.0)
                    } else {
                        val savedMealId = mealRepo.upsert(previewMeal.copy(id = 0L, isArchived = !sync && isEditing))
                        val logicalToday = dayBoundaryCalc.currentLogicalDay(offset)
                        val dateTime = if (date == logicalToday) LocalDateTime.now() else date.atTime(12, 0)
                        intakeRepo.upsert(
                            Intake(
                                mealId = savedMealId,
                                intakeType = type,
                                amount = amount!!,
                                dateTime = dateTime
                            )
                        )
                        trackedDayRepo.saveGoalSnapshot(date, 0.0, 0.0, 0.0, 0.0)
                    }
                }
                isSaveCompleted = true
                runCatching { NutriTrackerWidgetUpdater.enqueueUpdate(appContext) }
            } catch (e: Exception) {
                validationError = LocaleHelper.tr(isZh, "保存失败: ${e.message}", "Save failed: ${e.message}")
            } finally {
                isSaving = false
            }
        }
    }
}
