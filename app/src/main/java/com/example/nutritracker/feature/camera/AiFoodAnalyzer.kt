package com.example.nutritracker.feature.camera

import android.content.Context
import android.net.Uri
import com.example.nutritracker.data.entity.Meal
import com.example.nutritracker.data.entity.MealSource
import com.example.nutritracker.util.ImageUtils
import com.example.nutritracker.util.LocaleHelper
import com.example.nutritracker.util.UnitCalc
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLException

data class AnalysisResult(
    val nutritionResult: NutritionResult,
    val thumbnailPath: String?
) : java.io.Serializable

data class NutritionResult(
    @SerializedName("meal_name") val mealName: String = "",
    @SerializedName("total_calories") val totalCalories: Double = 0.0,
    @SerializedName("total_protein") val totalProtein: Double = 0.0,
    @SerializedName("total_fat") val totalFat: Double = 0.0,
    @SerializedName("total_carbs") val totalCarbs: Double = 0.0,
    @SerializedName("total_fiber_g") val totalFiberG: Double? = null,
    @SerializedName("total_sugars_g") val totalSugarsG: Double? = null,
    @SerializedName("total_saturated_fat_g") val totalSaturatedFatG: Double? = null,
    @SerializedName("total_sodium_mg") val totalSodiumMg: Double? = null,
    @SerializedName("total_cholesterol_mg") val totalCholesterolMg: Double? = null,
    @SerializedName("food_items") val foodItems: List<FoodItem> = emptyList()
) : java.io.Serializable {
    data class FoodItem(
        @SerializedName("name") val name: String = "",
        @SerializedName("weight_g") val weightG: Double = 0.0,
        @SerializedName("calories") val calories: Double = 0.0,
        @SerializedName("protein") val protein: Double = 0.0,
        @SerializedName("fat") val fat: Double = 0.0,
        @SerializedName("carbs") val carbs: Double = 0.0,
        @SerializedName("fiber_g") val fiberG: Double? = null,
        @SerializedName("sugars_g") val sugarsG: Double? = null,
        @SerializedName("saturated_fat_g") val saturatedFatG: Double? = null,
        @SerializedName("sodium_mg") val sodiumMg: Double? = null,
        @SerializedName("cholesterol_mg") val cholesterolMg: Double? = null,
        @SerializedName("dish") val dish: String? = null
    ) : java.io.Serializable
}

data class NutritionLabelAiResult(
    @SerializedName("name") val name: String = "",
    @SerializedName("basis_grams") val basisGrams: Double = 100.0,
    @SerializedName("basis_unit") val basisUnit: String = "g",
    @SerializedName("energy_value") val energyValue: Double? = null,
    @SerializedName("energy_unit") val energyUnit: String = "kJ",
    @SerializedName("protein_g") val proteinG: Double = 0.0,
    @SerializedName("fat_g") val fatG: Double = 0.0,
    @SerializedName("carbs_g") val carbsG: Double = 0.0,
    @SerializedName("saturated_fat_g") val saturatedFatG: Double? = null,
    @SerializedName("sugars_g") val sugarsG: Double? = null,
    @SerializedName("fiber_g") val fiberG: Double? = null,
    @SerializedName("sodium_mg") val sodiumMg: Double? = null,
    @SerializedName("raw_text") val rawText: String = ""
) {
    val isPerMl: Boolean
        get() = basisUnit.trim().lowercase(Locale.ROOT) in setOf("ml", "毫升")

    fun toCanonicalLabelText(): String {
        val safeBasis = if (basisGrams.isFinite() && basisGrams > 0.0) basisGrams else 100.0
        val basisStr = if (safeBasis == safeBasis.toLong().toDouble()) safeBasis.toLong().toString() else String.format(Locale.US, "%.1f", safeBasis)
        val unitLabel = if (isPerMl) "毫升" else "克"
        return buildString {
            appendLine("每${basisStr}${unitLabel}")
            energyValue?.takeIf { it.isFinite() && it >= 0.0 }?.let { ev ->
                val eUnit = if (energyUnit.trim().lowercase(Locale.ROOT) in setOf("kcal", "千卡", "大卡")) "千卡" else "千焦"
                appendLine("能量 ${formatNum(ev)}$eUnit")
            }
            appendLine("蛋白质 ${formatNum(proteinG.coerceAtLeast(0.0))}克")
            appendLine("脂肪 ${formatNum(fatG.coerceAtLeast(0.0))}克")
            saturatedFatG?.takeIf { it.isFinite() && it >= 0.0 }?.let {
                appendLine("饱和脂肪 ${formatNum(it)}克")
            }
            appendLine("碳水化合物 ${formatNum(carbsG.coerceAtLeast(0.0))}克")
            sugarsG?.takeIf { it.isFinite() && it >= 0.0 }?.let {
                appendLine("糖 ${formatNum(it)}克")
            }
            fiberG?.takeIf { it.isFinite() && it >= 0.0 }?.let {
                appendLine("膳食纤维 ${formatNum(it)}克")
            }
            sodiumMg?.takeIf { it.isFinite() && it >= 0.0 }?.let {
                appendLine("钠 ${formatNum(it)}毫克")
            }
        }.trim()
    }

    fun toMealPer100(fallbackName: String = ""): Meal? {
        val safeBasis = if (basisGrams.isFinite() && basisGrams > 0.0) basisGrams else 100.0
        val scale = 100.0 / safeBasis
        val kcalBasis = when {
            energyValue != null && energyValue.isFinite() && energyValue >= 0.0 -> {
                if (energyUnit.trim().lowercase(Locale.ROOT) in setOf("kcal", "千卡", "大卡")) energyValue
                else UnitCalc.kjToKcal(energyValue)
            }
            proteinG > 0.0 || fatG > 0.0 || carbsG > 0.0 -> proteinG * 4.0 + carbsG * 4.0 + fatG * 9.0
            else -> return null
        }
        val finalName = fallbackName.trim().ifEmpty { name.trim() }.ifEmpty { "包装食品" }
        return Meal(
            name = finalName,
            source = MealSource.MANUAL,
            energyKcal100 = Math.round(kcalBasis * scale * 10.0) / 10.0,
            proteins100 = proteinG.coerceAtLeast(0.0) * scale,
            fat100 = fatG.coerceAtLeast(0.0) * scale,
            carbohydrates100 = carbsG.coerceAtLeast(0.0) * scale,
            saturatedFat100 = saturatedFatG?.takeIf { it >= 0.0 }?.times(scale),
            sugars100 = sugarsG?.takeIf { it >= 0.0 }?.times(scale),
            fiber100 = fiberG?.takeIf { it >= 0.0 }?.times(scale),
            sodium100 = sodiumMg?.takeIf { it >= 0.0 }?.times(scale)
        )
    }

    private fun formatNum(v: Double): String =
        if (v == v.toLong().toDouble()) v.toLong().toString() else String.format(Locale.US, "%.1f", v)
}

class AiFoodAnalyzer(
    private val client: OkHttpClient,
    private val gson: Gson,
    private val apiKey: String,
    private val baseUrl: String,
    private val model: String,
    private val isZh: Boolean = LocaleHelper.isCurrentLocaleChinese()
) {

    private val isDeepSeekCompatible: Boolean
        get() {
            val normalizedModel = model.trim().lowercase(Locale.ROOT)
            val normalizedBaseUrl = baseUrl.trim().lowercase(Locale.ROOT)
            return normalizedModel.contains("deepseek") || normalizedBaseUrl.contains("deepseek")
        }

    suspend fun analyzeImages(
        context: Context,
        imageUris: List<Uri>,
        notes: String = ""
    ): Result<NutritionResult> = withContext(Dispatchers.IO) {
        try {
            if (imageUris.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException(LocaleHelper.tr(isZh, "请至少提供一张图片！", "Please provide at least one image."))
                )
            }
            val base64List = try {
                imageUris.map { ImageUtils.uriToCompressedBase64(context, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@withContext Result.failure(
                    Exception(
                        LocaleHelper.tr(
                            isZh,
                            "读取图片失败，请重新选择或拍摄后重试！",
                            "Failed to read the image. Please reselect or retake the photo and retry."
                        )
                    )
                )
            }
            executeChatRequest { isRetry ->
                buildImageRequestJson(base64List, notes, isRetry)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.failure(
                Exception(
                    LocaleHelper.tr(
                        isZh,
                        "图片分析失败，请稍后重试！",
                        "Image analysis failed. Please retry later."
                    )
                )
            )
        }
    }

    suspend fun analyzeNutritionLabel(
        context: Context,
        imageUri: Uri
    ): Result<NutritionLabelAiResult> = withContext(Dispatchers.IO) {
        try {
            val cleanBaseUrl = baseUrl.trim().trimEnd('/')
            if (cleanBaseUrl.isBlank() || model.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException(
                        LocaleHelper.tr(
                            isZh,
                            "请先在「设置」中配置 AI 接口与模型",
                            "Please configure AI API and model in Settings first."
                        )
                    )
                )
            }
            val base64 = ImageUtils.uriToCompressedBase64(context, imageUri, maxDim = 1440, quality = 88)
            val prompt = """
                请从这张包装食品营养成分表照片中准确提取数值，只返回严格 JSON 对象（不要 markdown 代码块或多余解释）：
                {
                  "name": "商品名称（看不到留空）",
                  "basis_grams": 100,
                  "basis_unit": "g",
                  "energy_value": 223,
                  "energy_unit": "kJ",
                  "protein_g": 0.0,
                  "fat_g": 0.0,
                  "carbs_g": 0.0,
                  "saturated_fat_g": null,
                  "sugars_g": null,
                  "fiber_g": null,
                  "sodium_mg": null,
                  "raw_text": "识别到的主要原文行"
                }
                规则：
                1. basis_unit 为 "g" 或 "ml"；如为“每份 30g”则 basis_grams=30, basis_unit="g"。
                2. energy_unit 保留原表单位 "kJ" 或 "kcal"，不要自行换算。
                3. 钠若是克请换算成毫克；未出现的选填项填 null。
            """.trimIndent()
            val payload = mapOf(
                "model" to model,
                "messages" to listOf(
                    mapOf(
                        "role" to "user",
                        "content" to listOf(
                            mapOf("type" to "text", "text" to prompt),
                            mapOf(
                                "type" to "image_url",
                                "image_url" to mapOf("url" to "data:image/jpeg;base64,$base64")
                            )
                        )
                    )
                ),
                "max_tokens" to 800
            )
            val request = Request.Builder()
                .url("$cleanBaseUrl/chat/completions")
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(gson.toJson(payload).toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(Exception(friendlyHttpError(response.code, body)))
                }
                val parsed = parseNutritionLabelJson(body, gson)
                    ?: return@withContext Result.failure(
                        Exception(
                            LocaleHelper.tr(
                                isZh,
                                "未能从照片中识别出有效的营养成分表，请拍清后重试",
                                "Could not recognize a valid nutrition label from the photo"
                            )
                        )
                    )
                Result.success(parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Result.failure(Exception(friendlyNetworkError(e)))
        } catch (e: Exception) {
            Result.failure(
                Exception(
                    e.message ?: LocaleHelper.tr(isZh, "营养表识别失败，请重试", "Label recognition failed")
                )
            )
        }
    }

    suspend fun analyzeText(description: String): Result<NutritionResult> = withContext(Dispatchers.IO) {
        try {
            if (description.isBlank()) {
                return@withContext Result.failure(
                    IllegalArgumentException(LocaleHelper.tr(isZh, "请输入食物描述！", "Please enter a meal description."))
                )
            }
            val trimmed = description.trim()
            executeChatRequest { isRetry ->
                buildTextRequestJson(trimmed, isRetry)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.failure(
                Exception(
                    LocaleHelper.tr(
                        isZh,
                        "文本分析失败，请稍后重试！",
                        "Text analysis failed. Please retry later."
                    )
                )
            )
        }
    }

    suspend fun analyzeIngredientList(
        description: String,
        explicitDish: String = ""
    ): Result<NutritionResult> = withContext(Dispatchers.IO) {
        try {
            val trimmed = description.trim()
            if (trimmed.isBlank()) {
                return@withContext Result.failure(
                    IllegalArgumentException(LocaleHelper.tr(isZh, "请输入食物描述！", "Please enter a meal description."))
                )
            }
            val chunks = splitLongInput(trimmed)
            if (chunks.size == 1) {
                return@withContext executeChatRequest { isRetry ->
                    buildIngredientListRequestJson(chunks.first(), explicitDish, isRetry)
                }
            }
            val mergedItems = mutableListOf<NutritionResult.FoodItem>()
            var lastMealName = explicitDish
            for (chunk in chunks) {
                val res = executeChatRequest { isRetry ->
                    buildIngredientListRequestJson(chunk, explicitDish, isRetry)
                }.getOrElse { return@withContext Result.failure(it) }
                if (lastMealName.isBlank() && res.mealName.isNotBlank()) {
                    lastMealName = res.mealName
                }
                mergedItems.addAll(res.foodItems)
            }
            Result.success(mergeNutritionResults(lastMealName, mergedItems))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                Exception(
                    e.message ?: LocaleHelper.tr(
                        isZh,
                        "文本分析失败，请稍后重试！",
                        "Text analysis failed. Please retry later."
                    )
                )
            )
        }
    }

    private sealed interface ChatOutcome {
        data class Success(val result: NutritionResult) : ChatOutcome
        data class Failure(val error: Throwable) : ChatOutcome
        data object Truncated : ChatOutcome
    }

    /**
     * Executes a chat completion request with at most [MAX_TRUNCATION_RETRIES] retries
     * when the model output is truncated (e.g. empty content / partial JSON with finish_reason=length).
     * Retries reuse a more compact prompt for the same analysis request.
     */
    private fun executeChatRequest(buildBody: (isRetry: Boolean) -> String): Result<NutritionResult> {
        val cleanBaseUrl = baseUrl.trim().trimEnd('/')
        if (cleanBaseUrl.isBlank() || model.isBlank()) {
            return Result.failure(
                IllegalStateException(
                    LocaleHelper.tr(
                        isZh,
                        "请先在设置中配置完整的 Base URL 和模型名称",
                        "Please configure Base URL and model name in Settings first."
                    )
                )
            )
        }

        var attempt = 0
        while (true) {
            val isRetry = attempt > 0
            val outcome = sendChatRequest(cleanBaseUrl, buildBody(isRetry))
            when (outcome) {
                is ChatOutcome.Success -> return Result.success(outcome.result)
                is ChatOutcome.Failure -> return Result.failure(outcome.error)
                ChatOutcome.Truncated -> {
                    if (attempt >= MAX_TRUNCATION_RETRIES) {
                        return Result.failure(
                            Exception(
                                LocaleHelper.tr(
                                    isZh,
                                    "AI 输出过长被截断，请简化描述或减少食物项后重试！",
                                    "AI output was truncated. Please shorten the description and retry."
                                )
                            )
                        )
                    }
                    attempt++
                }
            }
        }
    }

    private fun sendChatRequest(cleanBaseUrl: String, requestBody: String): ChatOutcome {
        val request = Request.Builder()
            .url("$cleanBaseUrl/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(requestBody.toRequestBody("application/json".toMediaType()))
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string()
                if (!response.isSuccessful) {
                    return@use ChatOutcome.Failure(Exception(friendlyHttpError(response.code, body)))
                }
                if (body.isNullOrBlank()) {
                    return@use ChatOutcome.Failure(
                        Exception(
                            LocaleHelper.tr(
                                isZh,
                                "AI 没有返回内容，请重试！",
                                "AI returned an empty response. Please retry."
                            )
                        )
                    )
                }

                val parsed = try {
                    parseResponseInternal(body)
                } catch (_: TruncatedResponseException) {
                    return@use ChatOutcome.Truncated
                } catch (_: JsonSyntaxException) {
                    return@use ChatOutcome.Failure(
                        Exception(
                            LocaleHelper.tr(
                                isZh,
                                "AI 返回的数据格式异常，请重试！",
                                "AI returned malformed data. Please retry."
                            )
                        )
                    )
                } catch (e: Exception) {
                    return@use ChatOutcome.Failure(
                        Exception(
                            e.message ?: LocaleHelper.tr(isZh, "分析结果解析失败，请重试！", "Failed to parse analysis result. Please retry.")
                        )
                    )
                }

                val result = parsed.result
                if (result.totalCalories <= 0.0 && result.foodItems.isEmpty()) {
                    return@use ChatOutcome.Failure(
                        Exception(
                            LocaleHelper.tr(
                                isZh,
                                "未检测到明显的食物或有效热量信息，请补充描述或重新拍摄！",
                                "No recognizable food or valid calorie data detected. Try adding notes or retaking the photo."
                            )
                        )
                    )
                }
                ChatOutcome.Success(result)
            }
        } catch (e: IOException) {
            ChatOutcome.Failure(Exception(friendlyNetworkError(e)))
        } catch (_: Exception) {
            ChatOutcome.Failure(
                Exception(
                    LocaleHelper.tr(
                        isZh,
                        "请求 AI 服务失败，请检查网络和设置后重试！",
                        "Failed to call the AI service. Please check your network and settings, then retry."
                    )
                )
            )
        }
    }

    private fun friendlyNetworkError(error: IOException): String = when (error) {
        is SocketTimeoutException -> LocaleHelper.tr(
            isZh,
            "请求超时，请检查网络后重试！",
            "Request timed out. Please check your network and retry."
        )
        is UnknownHostException, is ConnectException -> LocaleHelper.tr(
            isZh,
            "无法连接 AI 服务，请检查网络或 Base URL 配置！",
            "Cannot reach the AI service. Please check your network or Base URL."
        )
        is SSLException -> LocaleHelper.tr(
            isZh,
            "安全连接失败，请检查网络或代理设置！",
            "Secure connection failed. Please check your network or proxy settings."
        )
        else -> LocaleHelper.tr(
            isZh,
            "网络连接失败，请检查网络后重试！",
            "Network connection failed. Please check your network and retry."
        )
    }

    private fun friendlyHttpError(code: Int, body: String?): String {
        val base = when (code) {
            400 -> LocaleHelper.tr(isZh, "AI 请求参数有误（HTTP 400），请检查模型与配置", "AI request was rejected (HTTP 400). Check the model and settings.")
            401, 403 -> LocaleHelper.tr(isZh, "API Key 无效或无权限（HTTP $code），请检查设置", "Invalid API Key or permission denied (HTTP $code). Check your AI settings.")
            404 -> LocaleHelper.tr(isZh, "接口地址或模型不存在（HTTP 404），请检查 Base URL 和模型名称", "Endpoint or model not found (HTTP 404). Check Base URL and model name.")
            408 -> LocaleHelper.tr(isZh, "AI 服务请求超时（HTTP 408），请稍后重试", "AI service request timed out (HTTP 408). Please retry later.")
            429 -> LocaleHelper.tr(isZh, "请求过于频繁或额度不足（HTTP 429），请稍后重试", "Too many requests or quota exceeded (HTTP 429). Please retry later.")
            in 500..599 -> LocaleHelper.tr(isZh, "AI 服务暂时不可用（HTTP $code），请稍后重试", "AI service is temporarily unavailable (HTTP $code). Please retry later.")
            else -> LocaleHelper.tr(isZh, "AI 服务返回错误（HTTP $code）", "AI service returned an error (HTTP $code)")
        }
        val detail = extractErrorDetail(body)
        return if (detail.isNullOrBlank()) base else "$base: $detail"
    }

    private fun extractErrorDetail(body: String?): String? {
        val trimmed = body?.trim().orEmpty()
        if (!trimmed.startsWith("{")) return null
        return try {
            val root = gson.fromJson(trimmed, Map::class.java) as? Map<*, *> ?: return null
            val error = root["error"]
            val raw = when (error) {
                is Map<*, *> -> error["message"] as? String
                is String -> error
                else -> root["message"] as? String
            }
            raw?.replace(Regex("\\s+"), " ")?.trim()?.take(120)?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildImageRequestJson(base64Images: List<String>, notes: String, isRetry: Boolean = false): String {
        val prompt = if (isRetry) {
            val notesBlock = if (notes.isNotBlank()) (if (isZh) "\n用户补充说明：$notes\n" else "\nUser notes: $notes\n") else ""
            if (isZh) {
                """你是资深营养师与多模态食物识别专家。请将多张图片视为同一次餐食，识别所有食物及原料，按常见份量估算克重并计算热量与营养素。跨图不要重复计算，拆解复合菜品，估算烹饪油与调味料。只输出完整 JSON，不要 markdown 代码块、思考过程或额外说明。$notesBlock
${compactOutputSchema()}"""
            } else {
                """You are a senior dietitian and multimodal food recognition expert. Treat all photos as one meal, identify every food and ingredient, estimate weights in grams, and compute calories and nutrients. Avoid double-counting across images, decompose composite dishes, and include cooking oil and seasonings. Return ONLY complete JSON, with no markdown fences, thinking, or extra prose.$notesBlock
${compactOutputSchema()}"""
            }
        } else if (isZh) {
            val notesBlock = if (notes.isNotBlank()) "\n# 用户补充说明\n$notes\n" else ""
            """# Role
你是一个精通全球饮食、尤其是中国本土菜系（外卖、家常菜、地方小吃）的资深营养师与多模态计算机视觉专家。

# Task
我上传了多张同一次餐食的图片。请仔细分析这些图片，将它们视为同一次进食，识别其中的所有食物组件，估算其整体重量（克/g），并计算总热量、三大宏量营养素以及关键膳食微量指标。
$notesBlock
# Execution Rules
1. 跨图整合：综合所有图片内容，不要重复计算相同食物；不同食物合并计算。
2. 视觉剥离：将复合菜品（如番茄炒蛋、青椒炒肉）拆解为主要原料（如鸡蛋、番茄、烹饪油、肉类等）。
3. 本土化估计：结合中国普通盘子/碗的尺寸，合理估算克数（例如：一拳头米饭约150g，一份家常炒菜约200-300g）。
4. 隐性成分考量：估算烹饪用油和调味品（包括钠含量，如食盐、酱油）。

${outputSchemaPrompt()}"""
        } else {
            val notesBlock = if (notes.isNotBlank()) "\n# User Notes\n$notes\n" else ""
            """# Role
You are a senior registered dietitian and multimodal computer vision expert skilled in global cuisines, takeout, and home-cooked dishes.

# Task
I uploaded one or more photos of the same meal. Analyze all photos together as a single meal, identify all food components, estimate weights in grams (g), and compute total calories, macronutrients, and key micronutrients.
$notesBlock
# Execution Rules
1. Cross-image consolidation: Combine context across all images without double-counting the same dish across different angles.
2. Ingredient decomposition: Break composite dishes down into primary ingredients (e.g., protein, vegetables, staple carbs, cooking oil).
3. Realistic portion sizing: Infer grams using visual plate/bowl cues.
4. Hidden ingredients: Account for cooking oils, sauces, and sodium.

${outputSchemaPrompt()}"""
        }

        val contentList = mutableListOf<Map<String, Any>>()
        contentList.add(mapOf("type" to "text", "text" to prompt))
        base64Images.forEach { base64 ->
            contentList.add(
                mapOf(
                    "type" to "image_url",
                    "image_url" to mapOf(
                        "url" to "data:image/jpeg;base64,$base64",
                        "detail" to "auto"
                    )
                )
            )
        }

        return buildRequestPayload(contentList, maxTokens = 8192)
    }

    private fun buildTextRequestJson(description: String, isRetry: Boolean = false): String {
        val prompt = if (isZh) {
            val retryHint = if (isRetry) "\n注意：上一次输出被截断。请直接输出完整 JSON，不要思考过程、解释或代码块。" else ""
            """你是资深营养师。请解析以下餐食描述，拆分每项食物并按中国常见单人份估算克重，计算热量、宏量营养素和关键微量营养素。
描述：$description
要求：meal_name 和食物名用中文；未注明份量时按常见标准估算（一碗面约400g、一个鸡蛋约50g、一罐饮料330ml）；单位：g（weight_g/protein/fat/carbs/fiber_g/sugars_g/saturated_fat_g）、mg（sodium_mg/cholesterol_mg）、kcal（calories）。只输出完整 JSON，不要 markdown 代码块、注释或额外说明。$retryHint
${compactOutputSchema()}"""
        } else {
            val retryHint = if (isRetry) "\nNote: the previous output was truncated. Output the complete JSON directly, with no thinking, explanation, or code fences." else ""
            """You are a senior dietitian. Parse the meal description below into food items with realistic single-serving weights in grams, then compute calories, macronutrients, and key micronutrients.
Description: $description
Rules: use English for meal_name and food names; infer standard portions when unspecified (e.g., a bowl of noodles ~400g, one egg ~50g, a can of drink 330ml); units: g (weight_g/protein/fat/carbs/fiber_g/sugars_g/saturated_fat_g), mg (sodium_mg/cholesterol_mg), kcal (calories). Return ONLY complete JSON, with no markdown fences, comments, or extra prose.$retryHint
${compactOutputSchema()}"""
        }

        return buildRequestPayload(prompt, maxTokens = 4096)
    }

    private fun buildIngredientListRequestJson(
        description: String,
        explicitDish: String,
        isRetry: Boolean = false
    ): String {
        val retryHint = if (isRetry) "\n注意：上一次输出被截断。请直接输出完整 JSON，不要思考过程、解释或代码块。" else ""
        val dishRule = if (explicitDish.isNotBlank()) {
            "用户已指定菜名「$explicitDish」。属于该菜品的所有食材与调料，其 dish 字段必须填写「$explicitDish」；明确独立的食物（如单独的米饭、饮品）dish 留空。"
        } else {
            "dish 分组规则：1) 如果输入只是平铺的原料清单或几样独立食物，没有说明是一道菜，所有项的 dish 必须留空 \"\"，禁止把食材名拼成长菜名；2) 如果输入明确是一道菜（如“番茄炒蛋”、“做了一锅白菜豆腐汤”），所有食材（含葱姜油盐等调料）dish 填相同的简短通用菜名（2~8字，禁止拼接食材名）；3) 如果是多种菜混合（如“番茄炒蛋和一碗米饭”），属于菜品的填该菜名，独立食物 dish 留空。"
        }
        val prompt = """你是资深营养师。请解析以下饮食输入（可能是食材清单、口语描述或复制的菜谱），列出每项独立食材/食物，保留用户已给出的克重或热量，未给出时按常见标准合理估算。
输入：
$description

要求：
1. 严格尊重用户写出的克重、数量和热量（例如写了 300g 就按 300g，写了 8ml 按约 8g 估算，写了 2 个鸡蛋约 100g）；不要擅自把整道菜/整锅改成单人份。
2. 忽略“菜名：”“食材及对应热量：”“整道菜总热量：”等标题或汇总行，不要把它们当成食物项。
3. $dishRule
4. name 只写食物/食材本身名称（不要带菜名前缀或数量括号）；单位：g（weight_g/protein/fat/carbs/fiber_g/sugars_g/saturated_fat_g）、mg（sodium_mg/cholesterol_mg）、kcal（calories）。
5. 只输出完整 JSON，不要 markdown 代码块、注释或额外说明。$retryHint
${compactOutputSchema()}"""
        return buildRequestPayload(prompt, maxTokens = 4096)
    }

    private fun splitLongInput(text: String): List<String> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.size <= 10 && text.length <= 450) return listOf(text)
        val chunks = mutableListOf<String>()
        if (lines.size > 1) {
            val current = mutableListOf<String>()
            var currentLen = 0
            for (line in lines) {
                if (current.size >= 8 || (current.isNotEmpty() && currentLen + line.length > 350)) {
                    chunks.add(current.joinToString("\n"))
                    current.clear()
                    currentLen = 0
                }
                current.add(line)
                currentLen += line.length
            }
            if (current.isNotEmpty()) chunks.add(current.joinToString("\n"))
        } else {
            val parts = text.split(Regex("""[,，;；。]+""")).map { it.trim() }.filter { it.isNotBlank() }
            if (parts.size <= 1) return listOf(text)
            val current = mutableListOf<String>()
            var currentLen = 0
            for (part in parts) {
                if (current.size >= 8 || (current.isNotEmpty() && currentLen + part.length > 300)) {
                    chunks.add(current.joinToString("，"))
                    current.clear()
                    currentLen = 0
                }
                current.add(part)
                currentLen += part.length
            }
            if (current.isNotEmpty()) chunks.add(current.joinToString("，"))
        }
        return chunks.ifEmpty { listOf(text) }
    }

    private fun mergeNutritionResults(
        mealName: String,
        items: List<NutritionResult.FoodItem>
    ): NutritionResult {
        fun sumOpt(selector: (NutritionResult.FoodItem) -> Double?): Double? =
            items.mapNotNull(selector).takeIf { it.isNotEmpty() }?.sum()
        return NutritionResult(
            mealName = mealName,
            totalCalories = items.sumOf { it.calories },
            totalProtein = items.sumOf { it.protein },
            totalFat = items.sumOf { it.fat },
            totalCarbs = items.sumOf { it.carbs },
            totalFiberG = sumOpt { it.fiberG },
            totalSugarsG = sumOpt { it.sugarsG },
            totalSaturatedFatG = sumOpt { it.saturatedFatG },
            totalSodiumMg = sumOpt { it.sodiumMg },
            totalCholesterolMg = sumOpt { it.cholesterolMg },
            foodItems = items
        )
    }

    private fun buildRequestPayload(content: Any, maxTokens: Int): String {
        val payload = linkedMapOf<String, Any>(
            "model" to model,
            "messages" to listOf(mapOf("role" to "user", "content" to content)),
            "max_tokens" to maxTokens,
            "temperature" to 0.1
        )
        if (isDeepSeekCompatible) {
            // DeepSeek-compatible endpoints otherwise spend the output budget on reasoning and return empty content.
            payload["thinking"] = mapOf("type" to "disabled")
        }
        return gson.toJson(payload)
    }

    private fun compactOutputSchema(): String =
        """{"meal_name":"","total_calories":0,"total_protein":0,"total_fat":0,"total_carbs":0,"total_fiber_g":0,"total_sugars_g":0,"total_saturated_fat_g":0,"total_sodium_mg":0,"total_cholesterol_mg":0,"food_items":[{"name":"","dish":"","weight_g":0,"calories":0,"protein":0,"fat":0,"carbs":0,"fiber_g":0,"sugars_g":0,"saturated_fat_g":0,"sodium_mg":0,"cholesterol_mg":0}]}"""

    private fun outputSchemaPrompt(): String = if (isZh) {
        """# Output Format
只能返回标准 JSON（禁止 Markdown ```json 包裹、禁止注释、禁止任何前后说明文本）。
meal_name 应为自然概括中文名称，如"牛肉面加卤蛋"、"番茄炒蛋配米饭"。
单位说明：weight_g/protein/fat/carbs/fiber_g/sugars_g/saturated_fat_g 为克(g)，sodium_mg/cholesterol_mg 为毫克(mg)，calories 为千卡(kcal)。

{
  "meal_name": "概括性饮食名称",
  "total_calories": 0,
  "total_protein": 0.0,
  "total_fat": 0.0,
  "total_carbs": 0.0,
  "total_fiber_g": 0.0,
  "total_sugars_g": 0.0,
  "total_saturated_fat_g": 0.0,
  "total_sodium_mg": 0.0,
  "total_cholesterol_mg": 0.0,
  "food_items": [
    {
      "name": "食物或原料名称",
      "weight_g": 0,
      "calories": 0,
      "protein": 0.0,
      "fat": 0.0,
      "carbs": 0.0,
      "fiber_g": 0.0,
      "sugars_g": 0.0,
      "saturated_fat_g": 0.0,
      "sodium_mg": 0.0,
      "cholesterol_mg": 0.0
    }
  ]
}"""
    } else {
        """# Output Format
Return ONLY valid JSON (no Markdown ```json fences, no comments, no surrounding prose).
Return meal_name and every food_items[*].name in natural English (e.g. "Beef Noodle Soup with Egg", "Grilled Chicken Salad").
Units: weight_g/protein/fat/carbs/fiber_g/sugars_g/saturated_fat_g in grams (g); sodium_mg/cholesterol_mg in mg; calories in kcal.

{
  "meal_name": "Summary meal name in English",
  "total_calories": 0,
  "total_protein": 0.0,
  "total_fat": 0.0,
  "total_carbs": 0.0,
  "total_fiber_g": 0.0,
  "total_sugars_g": 0.0,
  "total_saturated_fat_g": 0.0,
  "total_sodium_mg": 0.0,
  "total_cholesterol_mg": 0.0,
  "food_items": [
    {
      "name": "Food or ingredient name in English",
      "weight_g": 0,
      "calories": 0,
      "protein": 0.0,
      "fat": 0.0,
      "carbs": 0.0,
      "fiber_g": 0.0,
      "sugars_g": 0.0,
      "saturated_fat_g": 0.0,
      "sodium_mg": 0.0,
      "cholesterol_mg": 0.0
    }
  ]
}"""
    }

    private data class ParsedChat(
        val result: NutritionResult,
        val finishReason: String?
    )

    private class TruncatedResponseException : Exception()

    private fun isLengthFinish(finishReason: String?): Boolean =
        finishReason.equals("length", ignoreCase = true)

    internal fun parseResponse(json: String): NutritionResult = parseResponseInternal(json).result

    private fun parseResponseInternal(json: String): ParsedChat {
        val root = try {
            gson.fromJson(json, Map::class.java) as? Map<*, *>
        } catch (_: Exception) {
            throw Exception(
                LocaleHelper.tr(
                    isZh,
                    "AI 返回的不是有效的 JSON，原始响应(${json.take(200)}...)",
                    "AI did not return valid JSON: ${json.take(200)}..."
                )
            )
        } ?: throw Exception(LocaleHelper.tr(isZh, "AI 响应为空", "AI response is empty"))

        val errorMap = root["error"] as? Map<*, *>
        if (errorMap != null) {
            val errorMsg = errorMap["message"] as? String ?: LocaleHelper.tr(isZh, "未知错误", "Unknown error")
            throw Exception(LocaleHelper.tr(isZh, "API 错误: $errorMsg", "API error: $errorMsg"))
        }

        @Suppress("UNCHECKED_CAST")
        val choices = root["choices"] as? List<Map<String, Any>>
            ?: throw Exception(LocaleHelper.tr(isZh, "AI 响应中没有 choices 字段", "Missing 'choices' field in AI response"))

        if (choices.isEmpty()) {
            throw Exception(
                LocaleHelper.tr(isZh, "AI 响应 choices 为空，可能模型不支持当前请求", "AI returned empty 'choices'")
            )
        }

        val choiceFirst = choices.first()
        val finishReason = choiceFirst["finish_reason"] as? String
        val message = choiceFirst["message"] as? Map<*, *>
            ?: throw Exception(
                if (isLengthFinish(finishReason)) {
                    LocaleHelper.tr(isZh, "AI 输出被截断", "AI output was truncated")
                } else {
                    LocaleHelper.tr(isZh, "AI 响应中缺少 message 字段", "Missing 'message' field in AI response")
                }
            )

        val contentObj = message["content"]
        val content: String = when (contentObj) {
            null -> {
                if (isLengthFinish(finishReason)) throw TruncatedResponseException()
                (message["refusal"] as? String)?.let {
                    throw Exception(LocaleHelper.tr(isZh, "AI 拒绝回答: $it", "AI refused: $it"))
                }
                throw Exception(
                    LocaleHelper.tr(isZh, "AI 响应中既无 content 也无 refusal 字段", "AI response has neither content nor refusal")
                )
            }
            is String -> contentObj
            is List<*> -> contentObj.mapNotNull { part ->
                val map = part as? Map<*, *> ?: return@mapNotNull null
                map["text"] as? String
            }.joinToString("")
            else -> contentObj.toString()
        }

        if (content.isBlank()) {
            if (isLengthFinish(finishReason)) throw TruncatedResponseException()
            val reason = finishReason ?: "unknown"
            throw Exception(
                LocaleHelper.tr(
                    isZh,
                    "AI 返回了空内容 (finish_reason=$reason)",
                    "AI returned empty content (finish_reason=$reason)"
                )
            )
        }

        val cleaned = extractJsonFromContent(content)
        if (cleaned.isBlank()) {
            if (isLengthFinish(finishReason)) throw TruncatedResponseException()
            throw Exception(LocaleHelper.tr(isZh, "AI 返回的内容中没有 JSON 数据", "No JSON data found in AI response"))
        }

        val result = try {
            gson.fromJson(cleaned, NutritionResult::class.java)
        } catch (e: Exception) {
            if (isLengthFinish(finishReason)) throw TruncatedResponseException()
            throw e
        } ?: run {
            if (isLengthFinish(finishReason)) throw TruncatedResponseException()
            throw Exception(LocaleHelper.tr(isZh, "解析结果为空", "Parsed result is empty"))
        }
        return ParsedChat(result, finishReason)
    }

    companion object {
        internal const val MAX_TRUNCATION_RETRIES = 1
        private val THINK_TAG_REGEX = Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE)

        /**
         * Strips reasoning `<think>` tags, markdown code fences, and surrounding prose to extract raw JSON.
         */
        fun extractJsonFromContent(content: String): String {
            var text = THINK_TAG_REGEX.replace(content, "").trim()

            while (text.startsWith("```")) {
                val firstNewline = text.indexOf('\n')
                text = if (firstNewline >= 0) {
                    text.substring(firstNewline + 1).trim()
                } else {
                    text.removePrefix("```json").removePrefix("```JSON").removePrefix("```").trim()
                }
            }
            while (text.endsWith("```")) {
                text = text.removeSuffix("```").trim()
            }

            if (!text.startsWith("{") && !text.startsWith("[")) {
                val braceStart = text.indexOf('{')
                val bracketStart = text.indexOf('[')
                val start = when {
                    braceStart >= 0 && bracketStart >= 0 -> minOf(braceStart, bracketStart)
                    braceStart >= 0 -> braceStart
                    bracketStart >= 0 -> bracketStart
                    else -> -1
                }
                if (start >= 0) {
                    text = text.substring(start)
                }
            }

            if (!text.endsWith("}") && !text.endsWith("]")) {
                val braceEnd = text.lastIndexOf('}')
                val bracketEnd = text.lastIndexOf(']')
                val end = maxOf(braceEnd, bracketEnd)
                if (end >= 0) {
                    text = text.substring(0, end + 1)
                }
            }

            return text.trim()
        }

        fun parseNutritionLabelJson(rawResponseOrJson: String, gson: Gson = Gson()): NutritionLabelAiResult? {
            val content = runCatching {
                val root = gson.fromJson(rawResponseOrJson, Map::class.java) as? Map<*, *>
                @Suppress("UNCHECKED_CAST")
                val choices = root?.get("choices") as? List<Map<String, Any>>
                val msg = choices?.firstOrNull()?.get("message") as? Map<*, *>
                when (val c = msg?.get("content")) {
                    is String -> c
                    is List<*> -> c.mapNotNull { (it as? Map<*, *>)?.get("text") as? String }.joinToString("")
                    else -> rawResponseOrJson
                }
            }.getOrDefault(rawResponseOrJson)

            val cleaned = extractJsonFromContent(content)
            if (cleaned.isBlank()) return null
            val parsed = runCatching { gson.fromJson(cleaned, NutritionLabelAiResult::class.java) }.getOrNull()
                ?: return null
            val hasEnergy = parsed.energyValue != null && parsed.energyValue.isFinite() && parsed.energyValue >= 0.0
            val hasMacro = parsed.proteinG > 0.0 || parsed.fatG > 0.0 || parsed.carbsG > 0.0
            if (!hasEnergy && !hasMacro) return null
            val safeBasis = if (parsed.basisGrams.isFinite() && parsed.basisGrams > 0.0) parsed.basisGrams else 100.0
            return parsed.copy(basisGrams = safeBasis)
        }
    }
}
