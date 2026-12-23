package com.example.nutritracker.feature.analytics

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nutritracker.data.dao.IntakeWithMeal
import com.example.nutritracker.data.entity.IntakeType
import com.example.nutritracker.data.entity.User
import com.example.nutritracker.data.entity.WeightLog
import com.example.nutritracker.data.repository.*
import com.example.nutritracker.feature.home.HomeViewModel
import com.example.nutritracker.feature.meal.formatIntakeAmount
import com.example.nutritracker.feature.meal.ingredientScale
import com.example.nutritracker.feature.meal.parts
import com.example.nutritracker.ui.components.DailyCaloriePoint
import com.example.nutritracker.ui.components.WeightChartPoint
import com.example.nutritracker.util.CalorieGoalCalc
import com.example.nutritracker.util.DayBoundaryCalc
import com.example.nutritracker.util.MicronutrientTotals
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject
import kotlin.math.roundToInt

data class MealPhotoItem(
    val intakeId: Long,
    val mealId: Long,
    val mealName: String,
    val intakeType: IntakeType,
    val dateTime: LocalDateTime,
    val imagePath: String,
    val amountG: Double,
    val kcal: Double,
    val carbsG: Double,
    val fatG: Double,
    val proteinG: Double,
    val foodItemsJson: String? = null,
    val amountLabel: String = "${amountG.roundToInt()} g",
    val itemScale: Double = 1.0
)

data class AiReviewUiState(
    val isLoading: Boolean = false,
    val text: String? = null,
    val fromCache: Boolean = false,
    val error: String? = null
)

enum class AnalyticsRange(val days: Int, val label: String, val labelEn: String) {
    WEEK(7, "近7天", "7 Days"),
    MONTH(30, "近30天", "30 Days"),
    QUARTER(90, "近90天", "90 Days");

    fun displayLabel(isZh: Boolean): String = if (isZh) label else labelEn
    fun chartTitle(isZh: Boolean): String = if (isZh) "${label}热量收支" else when (this) {
        WEEK -> "7-Day Calorie Balance"
        MONTH -> "30-Day Calorie Balance"
        QUARTER -> "90-Day Calorie Balance"
    }
}

data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val range: AnalyticsRange = AnalyticsRange.WEEK,
    val streakDays: Int = 0,
    val loggedDaysCount: Int = 0,
    val avgIntakeKcal: Double = 0.0,
    val avgGoalKcal: Double = 0.0,
    val avgBurnedKcal: Double = 0.0,
    val avgCarbsG: Double = 0.0,
    val avgFatG: Double = 0.0,
    val avgProteinG: Double = 0.0,
    val caloriePoints: List<DailyCaloriePoint> = emptyList(),
    val weightPoints: List<WeightChartPoint> = emptyList(),
    val weightWindowDays: Int = 30,
    val weightAvgDeltaKg: Double? = null,
    val targetWeightKg: Double? = null,
    val latestWeightKg: Double? = null,
    val usesImperial: Boolean = false,
    val useKj: Boolean = false,
    val periodAvgMicros: MicronutrientTotals = MicronutrientTotals(),
    val mealPhotos: List<MealPhotoItem> = emptyList(),
    val reviewFingerprint: String = "",
    val user: User? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val http: OkHttpClient,
    private val userRepo: UserRepository,
    private val intakeRepo: IntakeRepository,
    private val activityRepo: ActivityRepository,
    private val trackedDayRepo: TrackedDayRepository,
    private val weightLogRepo: WeightLogRepository,
    private val settingsRepo: SettingsRepository,
    private val dayBoundaryCalc: DayBoundaryCalc
) : ViewModel() {

    private val reviewPrefs by lazy {
        appContext.getSharedPreferences("ai_review_cache", Context.MODE_PRIVATE)
    }
    private val _reviewState = MutableStateFlow(AiReviewUiState())
    val reviewState: StateFlow<AiReviewUiState> = _reviewState.asStateFlow()

    private val _range = MutableStateFlow(AnalyticsRange.WEEK)
    private val resumeTick = MutableStateFlow(0L)

    val state: StateFlow<AnalyticsUiState> = combine(
        _range,
        settingsRepo.dayBoundaryMinutes,
        settingsRepo.kcalAdjustment,
        settingsRepo.useKj,
        resumeTick
    ) { range, offset, kcalAdj, useKj, _ ->
        Triple(range, offset, kcalAdj to useKj)
    }.flatMapLatest { (range, offset, adjAndKj) ->
        val (kcalAdj, useKj) = adjAndKj
        val today = dayBoundaryCalc.currentLogicalDay(offset)
        val startDate = today.minusDays(range.days.toLong() - 1L)
        // Fetch at least 90 days for streak calculation even if viewing 7 days
        val streakWindowStart = minOf(startDate, today.minusDays(89))

        combine(
            userRepo.getUserFlow(),
            intakeRepo.getWithMealByLogicalDayRangeFlow(streakWindowStart, today, offset),
            activityRepo.getByLogicalDayRangeFlow(startDate, today, offset),
            trackedDayRepo.getByDateRangeFlow(startDate, today),
            weightLogRepo.getAllFlow()
        ) { user, allWindowIntakes, periodActivities, trackedDays, weightLogs ->
            val intakesByDay = allWindowIntakes.groupBy {
                dayBoundaryCalc.logicalDayOf(it.intake.dateTime, offset)
            }
            val activitiesByDay = periodActivities.groupBy {
                dayBoundaryCalc.logicalDayOf(it.dateTime, offset)
            }
            val trackedByDate = trackedDays.associateBy { it.date }

            val streak = computeStreak(today, intakesByDay)

            val daysList = (0 until range.days).map { i -> startDate.plusDays(i.toLong()) }
            val fallbackBaseGoal = user?.let {
                CalorieGoalCalc.getTotalKcalGoal(it, kcalAdj, 0.0, today)
            } ?: 0.0

            val points = daysList.map { day ->
                val dayIntakes = intakesByDay[day].orEmpty()
                val dayActivities = activitiesByDay[day].orEmpty()
                val intakeKcal = dayIntakes.sumOf { it.meal.energyKcal100 * it.intake.amount / 100.0 }
                val burnedKcal = dayActivities.sumOf { it.burnedKcal }
                val goalKcal = trackedByDate[day]?.calorieGoal?.takeIf { it > 0.0 }
                    ?: (if (user == null) 0.0 else fallbackBaseGoal + burnedKcal)
                DailyCaloriePoint(
                    date = day,
                    intakeKcal = intakeKcal,
                    goalKcal = goalKcal,
                    burnedKcal = burnedKcal
                )
            }

            val activeDays = points.filter { !intakesByDay[it.date].isNullOrEmpty() }
            val periodIntakes = daysList.flatMap { intakesByDay[it].orEmpty() }
            val divisor = activeDays.size.coerceAtLeast(1).toDouble()

            val totalCarbs = periodIntakes.sumOf { it.meal.carbohydrates100 * it.intake.amount / 100.0 }
            val totalFat = periodIntakes.sumOf { it.meal.fat100 * it.intake.amount / 100.0 }
            val totalProtein = periodIntakes.sumOf { it.meal.proteins100 * it.intake.amount / 100.0 }

            val weightWindowDays = maxOf(range.days, 30)
            val weightChartPoints = computeWeightTrendPoints(
                allLogs = weightLogs,
                windowStart = today.minusDays(weightWindowDays.toLong() - 1L),
                windowEnd = today
            )
            val weightAvgDeltaKg = if (weightChartPoints.size >= 2) {
                val firstAvg = weightChartPoints.first().movingAvg7dKg
                val lastAvg = weightChartPoints.last().movingAvg7dKg
                if (firstAvg != null && lastAvg != null) lastAvg - firstAvg else null
            } else null

            val photos = allWindowIntakes
                .filter { !it.meal.localImagePath.isNullOrBlank() && File(it.meal.localImagePath).exists() }
                .sortedByDescending { it.intake.dateTime }
                .distinctBy { it.meal.localImagePath }
                .take(24)
                .map {
                    val factor = it.intake.amount / 100.0
                    val parts = it.meal.parts()
                    MealPhotoItem(
                        intakeId = it.intake.id,
                        mealId = it.meal.id,
                        mealName = it.meal.name,
                        intakeType = it.intake.intakeType,
                        dateTime = it.intake.dateTime,
                        imagePath = it.meal.localImagePath!!,
                        amountG = it.intake.amount,
                        kcal = it.meal.energyKcal100 * factor,
                        carbsG = it.meal.carbohydrates100 * factor,
                        fatG = it.meal.fat100 * factor,
                        proteinG = it.meal.proteins100 * factor,
                        foodItemsJson = it.meal.foodItemsJson,
                        amountLabel = it.meal.formatIntakeAmount(it.intake.amount, it.intake.unit),
                        itemScale = it.meal.ingredientScale(it.intake.amount, parts)
                    )
                }

            val avgIn = if (activeDays.isNotEmpty()) activeDays.sumOf { it.intakeKcal } / activeDays.size else 0.0
            val avgGoal = points.map { it.goalKcal }.filter { it > 0 }.average().takeIf { !it.isNaN() } ?: 0.0
            val avgBurned = points.sumOf { it.burnedKcal } / range.days
            val fingerprint = computeFingerprint(range, activeDays.size, avgIn, avgGoal, totalCarbs / divisor, totalFat / divisor, totalProtein / divisor, points)

            AnalyticsUiState(
                isLoading = false,
                range = range,
                streakDays = streak,
                loggedDaysCount = activeDays.size,
                avgIntakeKcal = avgIn,
                avgGoalKcal = avgGoal,
                avgBurnedKcal = avgBurned,
                avgCarbsG = totalCarbs / divisor,
                avgFatG = totalFat / divisor,
                avgProteinG = totalProtein / divisor,
                caloriePoints = points,
                weightPoints = weightChartPoints,
                weightWindowDays = weightWindowDays,
                weightAvgDeltaKg = weightAvgDeltaKg,
                targetWeightKg = user?.targetWeightKg,
                latestWeightKg = weightLogs.firstOrNull()?.weightKg ?: user?.weightKg,
                usesImperial = user?.usesImperialUnits ?: false,
                useKj = useKj,
                periodAvgMicros = HomeViewModel.sumMicronutrients(periodIntakes, divisor),
                mealPhotos = photos,
                reviewFingerprint = fingerprint,
                user = user
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AnalyticsUiState())

    fun selectRange(range: AnalyticsRange) {
        _range.value = range
        _reviewState.value = AiReviewUiState()
    }

    fun onResumed() {
        resumeTick.value = System.currentTimeMillis()
    }

    fun generateAiReview(forceRefresh: Boolean = false) {
        val snap = state.value
        if (snap.loggedDaysCount == 0) {
            _reviewState.value = AiReviewUiState(error = "当前周期暂无饮食记录，无法生成复盘")
            return
        }
        val cacheKey = "review_v2_${snap.range.name}_${snap.reviewFingerprint}"
        val cached = if (forceRefresh) null else reviewPrefs.getString(cacheKey, null)
        if (!cached.isNullOrBlank()) {
            _reviewState.value = AiReviewUiState(text = cached, fromCache = true)
            return
        }
        viewModelScope.launch {
            _reviewState.value = AiReviewUiState(isLoading = true)
            val apiKey = settingsRepo.aiApiKey.first().trim()
            val baseUrl = settingsRepo.aiBaseUrl.first().trim().trimEnd('/')
            val model = settingsRepo.aiModel.first().trim()
            if (apiKey.isBlank() || baseUrl.isBlank() || model.isBlank()) {
                _reviewState.value = AiReviewUiState(error = "请先在「设置」中配置 AI 接口与模型")
                return@launch
            }
            val summary = buildString {
                appendLine("周期：${snap.range.label}（已记 ${snap.loggedDaysCount}/${snap.range.days} 天）")
                appendLine("日均摄入：${snap.avgIntakeKcal.roundToInt()} kcal" + if (snap.avgGoalKcal > 0) "（目标 ${snap.avgGoalKcal.roundToInt()} kcal）" else "")
                appendLine("日均三大营养素：碳水 ${snap.avgCarbsG.roundToInt()}g，脂肪 ${snap.avgFatG.roundToInt()}g，蛋白质 ${snap.avgProteinG.roundToInt()}g")
                appendLine("日均膳食纤维 ${snap.periodAvgMicros.fiberG.roundToInt()}g，钠 ${snap.periodAvgMicros.sodiumMg.roundToInt()}mg")
                snap.weightAvgDeltaKg?.let { delta ->
                    appendLine("体重7日均线变化：${String.format(java.util.Locale.US, "%+.1f", delta)} kg")
                }
                appendLine("每日热量明细：" + snap.caloriePoints.filter { it.intakeKcal > 0 }.joinToString("，") { "${it.date}:${it.intakeKcal.roundToInt()}" })
            }
            val prompt = "你是一位务实的中文营养师。基于以下饮食摘要，用简洁的 3 条要点给出客观评价与可执行改进建议（每条不超过 40 字，不要寒暄）：\n$summary"
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bodyJson = Gson().toJson(
                        mapOf(
                            "model" to model,
                            "messages" to listOf(mapOf("role" to "user", "content" to prompt)),
                            "max_tokens" to 1500
                        )
                    )
                    val req = Request.Builder()
                        .url("$baseUrl/chat/completions")
                        .addHeader("Authorization", "Bearer $apiKey")
                        .addHeader("Content-Type", "application/json")
                        .post(bodyJson.toRequestBody("application/json".toMediaType()))
                        .build()
                    http.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val map = Gson().fromJson(body, Map::class.java)
                        @Suppress("UNCHECKED_CAST")
                        val choices = map?.get("choices") as? List<Map<String, Any>>
                        val first = choices?.firstOrNull()
                        val finishReason = first?.get("finish_reason") as? String
                        val msg = first?.get("message") as? Map<*, *>
                        val content = (msg?.get("content") as? String)?.trim().orEmpty()
                        if (content.isEmpty()) error("模型返回为空")
                        if (finishReason == "length" && content.length < 20) {
                            error("输出被截断（max_tokens 不足），请重试")
                        }
                        content
                    }
                }
            }
            result.onSuccess { text ->
                if (text.length >= 10) {
                    reviewPrefs.edit().putString(cacheKey, text).apply()
                }
                _reviewState.value = AiReviewUiState(text = text, fromCache = false)
            }.onFailure { err ->
                _reviewState.value = AiReviewUiState(error = "复盘生成失败：${err.message}")
            }
        }
    }

    private fun computeFingerprint(
        range: AnalyticsRange,
        loggedDays: Int,
        avgIn: Double,
        avgGoal: Double,
        avgC: Double,
        avgF: Double,
        avgP: Double,
        points: List<DailyCaloriePoint>
    ): String {
        val raw = buildString {
            append(range.name).append('|').append(loggedDays).append('|')
            append(avgIn.roundToInt()).append('|').append(avgGoal.roundToInt()).append('|')
            append(avgC.roundToInt()).append('|').append(avgF.roundToInt()).append('|').append(avgP.roundToInt()).append('|')
            points.forEach { append(it.date).append(':').append(it.intakeKcal.roundToInt()).append(',') }
        }
        return MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
    }

    private fun computeStreak(today: LocalDate, intakesByDay: Map<LocalDate, List<IntakeWithMeal>>): Int {
        var cursor = if (!intakesByDay[today].isNullOrEmpty()) today else today.minusDays(1)
        var count = 0
        while (!intakesByDay[cursor].isNullOrEmpty()) {
            count++
            cursor = cursor.minusDays(1)
        }
        return count
    }

    companion object {
        fun computeWeightTrendPoints(
            allLogs: List<WeightLog>,
            windowStart: LocalDate,
            windowEnd: LocalDate
        ): List<WeightChartPoint> {
            val sorted = allLogs
                .filter { it.weightKg.isFinite() && it.weightKg > 0.0 }
                .sortedBy { it.date }
                .associateBy { it.date }
                .values
                .sortedBy { it.date }
            return sorted
                .filter { !it.date.isBefore(windowStart) && !it.date.isAfter(windowEnd) }
                .map { log ->
                    val avgStart = log.date.minusDays(6)
                    val windowValues = sorted.filter { !it.date.isBefore(avgStart) && !it.date.isAfter(log.date) }
                    val avg = if (windowValues.isNotEmpty()) windowValues.map { it.weightKg }.average() else null
                    WeightChartPoint(
                        date = log.date,
                        weightKg = log.weightKg,
                        movingAvg7dKg = avg
                    )
                }
        }
    }
}
