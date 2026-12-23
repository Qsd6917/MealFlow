package com.example.nutritracker.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.nutritracker.data.entity.IntakeType
import com.example.nutritracker.data.entity.Meal
import com.example.nutritracker.data.entity.MealSource
import com.example.nutritracker.data.entity.WaterIntake
import com.example.nutritracker.feature.camera.AnalysisTask
import com.example.nutritracker.feature.camera.NutritionResult
import com.example.nutritracker.feature.meal.FoodReferenceDb
import com.example.nutritracker.feature.meal.IngredientParser
import kotlinx.coroutines.launch
import com.example.nutritracker.ui.theme.Dimens
import com.example.nutritracker.ui.theme.LocalUseDarkTheme
import com.example.nutritracker.ui.theme.WaterColor
import com.example.nutritracker.ui.theme.WaterColorDark
import com.example.nutritracker.util.LocalIsChinese
import com.example.nutritracker.util.LocaleHelper
import com.example.nutritracker.util.tr
import com.example.nutritracker.util.UnitCalc
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Shared step-snapping numeric slider picker dialog (replaces duplicated Onboarding/Profile dialogs).
 */
@Composable
fun NumberPickerDialog(
    title: String,
    unit: String,
    initialValue: Double,
    range: ClosedFloatingPointRange<Double>,
    step: Double = 0.1,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    fun snapTenth(v: Double): Double =
        ((v.coerceIn(range) * 10.0).roundToInt() / 10.0).coerceIn(range)

    fun snap(v: Double): Double {
        val clamped = v.coerceIn(range)
        if (step <= 0.0) return clamped
        val stepped = ((clamped - range.start) / step).roundToInt() * step + range.start
        return snapTenth(stepped)
    }

    var currentValue by remember { mutableStateOf(snap(initialValue)) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.ContentPadding),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            shape = MaterialTheme.shapes.extraLarge
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = MaterialTheme.shapes.large
                ) {
                    Text(
                        text = "${String.format(Locale.US, "%.1f", currentValue)} $unit",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Dimens.CardInnerPaddingCompact),
                        textAlign = TextAlign.Center
                    )
                }

                // Continuous slider with snap-to-step (avoids rendering 1000+ M3 step ticks)
                Slider(
                    value = currentValue.toFloat(),
                    onValueChange = { currentValue = snap(it.toDouble()) },
                    valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        listOf(-1.0, -0.5, -0.1),
                        listOf(1.0, 0.5, 0.1)
                    ).forEach { rowDeltas ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowDeltas.forEach { delta ->
                                FilledTonalButton(
                                    onClick = { currentValue = snapTenth(currentValue + delta) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = if (delta > 0) "+${String.format(Locale.US, "%.1f", delta)}"
                                        else String.format(Locale.US, "%.1f", delta),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = { onConfirm(currentValue) }) { Text(tr("确定", "Confirm")) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDatePickerDialog(
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.toEpochDay() * 86400000L
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        onConfirm(LocalDate.ofEpochDay(millis / 86400000L))
                    }
                }
            ) { Text(tr("确定", "Confirm")) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) }
        },
        colors = DatePickerDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        DatePicker(
            state = datePickerState,
            colors = DatePickerDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                selectedDayContainerColor = MaterialTheme.colorScheme.primary,
                selectedDayContentColor = MaterialTheme.colorScheme.onPrimary,
                todayContentColor = MaterialTheme.colorScheme.primary,
                todayDateBorderColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

/**
 * Natural-language Quick AI Meal Logging dialog.
 */
@Composable
fun QuickAiTextLogDialog(
    initialType: IntakeType,
    initialText: String = "",
    onDismiss: () -> Unit,
    onSubmit: (description: String, type: IntakeType) -> Unit
) {
    var text by remember { mutableStateOf(initialText) }
    var selectedType by remember { mutableStateOf(initialType) }
    val isZh = LocalIsChinese.current
    val examples = remember(isZh) {
        if (isZh) {
            listOf(
                "一碗牛肉面加一个卤蛋",
                "两片全麦面包 + 无糖拿铁",
                "轻食鸡胸肉沙拉配油醋汁",
                "黄焖鸡米饭微辣外卖"
            )
        } else {
            listOf(
                "A bowl of beef noodle soup with a boiled egg",
                "Two slices of whole wheat toast + iced Americano",
                "Grilled chicken breast salad with vinaigrette",
                "Salmon poke bowl with brown rice and avocado"
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                Text(tr("AI 一句话记餐", "AI Quick Text Log"), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = tr(
                        "描述吃了什么及大致份量，AI 将自动估算热量、宏量与微量营养素",
                        "Describe what you ate and approximate portions — AI estimates calories, macros & micros"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(tr("饮食描述", "Meal description")) },
                    placeholder = {
                        Text(tr("例：一碗番茄鸡蛋面加半个煎蛋", "e.g., Chicken bowl with steamed rice and broccoli"))
                    },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    examples.forEach { sample ->
                        SuggestionChip(
                            onClick = { text = sample },
                            label = { Text(sample, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IntakeType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(mealTypeLabel(type), style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(text.trim(), selectedType) },
                enabled = text.isNotBlank()
            ) {
                Text(tr("开始解析", "Analyze"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}

/**
 * Interactive preview & portion-tuning dialog before committing AI recognition results to Room.
 */
@Composable
fun AiResultReviewDialog(
    task: AnalysisTask,
    useKj: Boolean,
    foodLibrary: List<Meal> = emptyList(),
    onSaveCustomFood: (suspend (Meal) -> Result<Meal>)? = null,
    onDismiss: () -> Unit,
    onDiscard: () -> Unit,
    onConfirm: (
        mealName: String,
        intakeType: IntakeType,
        date: LocalDate,
        multiplier: Double,
        items: List<NutritionResult.FoodItem>,
        fallbackResult: NutritionResult,
        thumbnailPath: String?
    ) -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        FoodReferenceDb.load(context)
    }

    val analysisResult = task.result ?: return
    val raw = analysisResult.nutritionResult
    val defaultMealLabel = tr("AI 识别食物", "AI Analyzed Meal")

    var mealName by remember(task.id) {
        mutableStateOf(
            raw.mealName.ifBlank {
                raw.foodItems.take(3).joinToString(" + ") { it.name }.ifBlank { defaultMealLabel }
            }
        )
    }
    var intakeType by remember(task.id) { mutableStateOf(task.intakeType) }
    var date by remember(task.id) { mutableStateOf(task.date) }
    var multiplier by remember(task.id) { mutableDoubleStateOf(task.multiplier) }
    var items by remember(task.id) { mutableStateOf(raw.foodItems) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showFullScreenImage by remember { mutableStateOf(false) }
    // null = closed, -1 = add new item, >= 0 = edit existing index
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    val hasAnyItems = items.isNotEmpty()
    val useFallback = !hasAnyItems && raw.foodItems.isEmpty()
    val baseKcal = if (hasAnyItems) items.sumOf { it.calories } else if (useFallback) raw.totalCalories else 0.0
    val baseWeight = if (hasAnyItems) items.sumOf { it.weightG } else if (useFallback) 100.0 else 0.0
    val baseCarbs = if (hasAnyItems) items.sumOf { it.carbs } else if (useFallback) raw.totalCarbs else 0.0
    val baseFat = if (hasAnyItems) items.sumOf { it.fat } else if (useFallback) raw.totalFat else 0.0
    val baseProtein = if (hasAnyItems) items.sumOf { it.protein } else if (useFallback) raw.totalProtein else 0.0

    val scaledKcal = baseKcal * multiplier
    val scaledWeight = baseWeight * multiplier
    val scaledCarbs = baseCarbs * multiplier
    val scaledFat = baseFat * multiplier
    val scaledProtein = baseProtein * multiplier

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 680.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = tr("确认识别结果", "Review Analysis"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = tr("稍后确认", "Review later"))
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val thumb = analysisResult.thumbnailPath
                            if (thumb != null && File(thumb).exists()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(File(thumb))
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = tr("点击查看大图", "Tap to view full image"),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(MaterialTheme.shapes.medium)
                                        .clickable { showFullScreenImage = true }
                                )
                            }
                            OutlinedTextField(
                                value = mealName,
                                onValueChange = { mealName = it },
                                label = { Text(tr("餐食名称", "Meal name")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Summary card
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = UnitCalc.formatEnergy(scaledKcal, useKj),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "${scaledWeight.roundToInt()}g",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Text(
                                    text = tr(
                                        "碳水 ${scaledCarbs.roundToInt()}g · 脂肪 ${scaledFat.roundToInt()}g · 蛋白质 ${scaledProtein.roundToInt()}g",
                                        "Carbs ${scaledCarbs.roundToInt()}g · Fat ${scaledFat.roundToInt()}g · Protein ${scaledProtein.roundToInt()}g"
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }

                    // Portion multiplier chips
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = tr("份量倍率调整", "Portion Multiplier"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0.5, 0.75, 1.0, 1.25, 1.5, 2.0).forEach { factor ->
                                    FilterChip(
                                        selected = kotlin.math.abs(multiplier - factor) < 0.01,
                                        onClick = { multiplier = factor },
                                        label = { Text("${factor}x") }
                                    )
                                }
                            }
                        }
                    }

                    // Meal type & date
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IntakeType.entries.forEach { type ->
                                    FilterChip(
                                        selected = intakeType == type,
                                        onClick = { intakeType = type },
                                        label = { Text(mealTypeLabel(type)) }
                                    )
                                }
                            }
                            val isZh = LocalIsChinese.current
                            OutlinedButton(
                                onClick = { showDatePicker = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.CalendarMonth, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    tr(
                                        "记录日期：${LocaleHelper.formatFullDate(date, true)}",
                                        "Date: ${LocaleHelper.formatFullDate(date, false)}"
                                    )
                                )
                            }
                        }
                    }

                    // Sub-items preview & editing
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tr(
                                    "识别明细 (${items.size} 项，点名称可纠错)",
                                    "Detected Items (${items.size} — tap to edit)"
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { editingIndex = -1 },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(2.dp))
                                Text(tr("添加", "Add"))
                            }
                        }
                    }
                    if (items.isEmpty()) {
                        item {
                            Text(
                                text = tr(
                                    "暂无明细，点击右上角「添加」手动补充食材。",
                                    "No items yet. Tap Add to enter an ingredient."
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    } else {
                        itemsIndexed(items) { idx, item ->
                            ReviewSubItemRow(
                                item = item,
                                multiplier = multiplier,
                                useKj = useKj,
                                onEdit = { editingIndex = idx },
                                onUpdateWeight = { newBaseWeight ->
                                    val safeNew = newBaseWeight.coerceAtLeast(1.0)
                                    val ratio = if (item.weightG > 0) safeNew / item.weightG else 1.0
                                    items = items.toMutableList().apply {
                                        set(
                                            idx,
                                            item.copy(
                                                weightG = safeNew,
                                                calories = item.calories * ratio,
                                                protein = item.protein * ratio,
                                                fat = item.fat * ratio,
                                                carbs = item.carbs * ratio,
                                                fiberG = item.fiberG?.times(ratio),
                                                sugarsG = item.sugarsG?.times(ratio),
                                                saturatedFatG = item.saturatedFatG?.times(ratio),
                                                sodiumMg = item.sodiumMg?.times(ratio),
                                                cholesterolMg = item.cholesterolMg?.times(ratio)
                                            )
                                        )
                                    }
                                },
                                onRemove = {
                                    items = items.filterIndexed { i, _ -> i != idx }
                                },
                                canRemove = true
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDiscard,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr("丢弃", "Discard"))
                    }
                    Button(
                        onClick = {
                            onConfirm(
                                mealName,
                                intakeType,
                                date,
                                multiplier,
                                items,
                                raw,
                                analysisResult.thumbnailPath
                            )
                        },
                        enabled = mealName.isNotBlank() && (items.isNotEmpty() || useFallback),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Icon(Icons.Filled.Check, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("确认记录", "Confirm Log"))
                    }
                }
            }
        }
    }

    editingIndex?.let { idx ->
        val initial = if (idx >= 0 && idx < items.size) items[idx] else null
        ReviewItemEditDialog(
            initialItem = initial,
            useKj = useKj,
            foodLibrary = foodLibrary,
            onSaveCustomFood = onSaveCustomFood,
            onDismiss = { editingIndex = null },
            onSave = { updated ->
                items = if (idx >= 0 && idx < items.size) {
                    items.toMutableList().apply { set(idx, updated) }
                } else {
                    items + updated
                }
                editingIndex = null
            }
        )
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = date,
            onDismiss = { showDatePicker = false },
            onConfirm = { date = it; showDatePicker = false }
        )
    }

    if (showFullScreenImage && analysisResult.thumbnailPath != null) {
        FullScreenImageDialog(
            imagePath = analysisResult.thumbnailPath,
            onDismiss = { showFullScreenImage = false }
        )
    }
}

@Composable
private fun ReviewSubItemRow(
    item: NutritionResult.FoodItem,
    multiplier: Double,
    useKj: Boolean,
    onEdit: () -> Unit,
    onUpdateWeight: (Double) -> Unit,
    onRemove: () -> Unit,
    canRemove: Boolean
) {
    var weightText by remember(item.name, item.weightG) {
        mutableStateOf(item.weightG.roundToInt().toString())
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = onEdit)
                    .padding(vertical = 2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = tr("修改食材", "Edit item"),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = UnitCalc.formatEnergy(item.calories * multiplier, useKj),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            OutlinedTextField(
                value = weightText,
                onValueChange = { raw ->
                    weightText = raw
                    raw.toDoubleOrNull()?.takeIf { it > 0 }?.let { onUpdateWeight(it) }
                },
                label = { Text(tr("克", "g")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(82.dp)
            )
            if (canRemove) {
                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = tr("移除子项", "Remove item"),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private fun formatCompactDecimal(value: Double): String {
    if (!value.isFinite()) return ""
    val rounded = (value * 10.0).roundToInt() / 10.0
    return if (kotlin.math.abs(rounded - rounded.roundToInt()) < 0.05) {
        rounded.roundToInt().toString()
    } else {
        String.format(Locale.US, "%.1f", rounded)
    }
}

@Composable
private fun ReviewItemEditDialog(
    initialItem: NutritionResult.FoodItem?,
    useKj: Boolean,
    foodLibrary: List<Meal>,
    onSaveCustomFood: (suspend (Meal) -> Result<Meal>)?,
    onDismiss: () -> Unit,
    onSave: (NutritionResult.FoodItem) -> Unit
) {
    val isEdit = initialItem != null
    val originalName = initialItem?.name?.trim().orEmpty()
    val initBaseW = initialItem?.weightG?.takeIf { it > 0 } ?: 100.0
    val initFactor = 100.0 / initBaseW

    var name by remember(initialItem) { mutableStateOf(originalName) }
    var weightText by remember(initialItem) {
        mutableStateOf(if (isEdit) initBaseW.roundToInt().toString() else "100")
    }
    var kcal100Text by remember(initialItem) {
        mutableStateOf(if (isEdit) formatCompactDecimal(initialItem.calories * initFactor) else "")
    }
    var protein100Text by remember(initialItem) {
        mutableStateOf(if (isEdit) formatCompactDecimal(initialItem.protein * initFactor) else "")
    }
    var fat100Text by remember(initialItem) {
        mutableStateOf(if (isEdit) formatCompactDecimal(initialItem.fat * initFactor) else "")
    }
    var carbs100Text by remember(initialItem) {
        mutableStateOf(if (isEdit) formatCompactDecimal(initialItem.carbs * initFactor) else "")
    }

    var selectedMeal by remember(initialItem) { mutableStateOf<Meal?>(null) }
    var selectedSource by remember(initialItem) { mutableStateOf<String?>(null) }
    var manualOverridden by remember(initialItem) { mutableStateOf(false) }
    var nameChanged by remember(initialItem) { mutableStateOf(false) }
    var showManualFields by remember(initialItem) { mutableStateOf(!isEdit) }
    var energyIsKj by remember(initialItem) { mutableStateOf(false) }
    var saveToLibrary by remember(initialItem) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val candidates = remember(name, foodLibrary) {
        IngredientParser.searchFoodCandidates(name, foodLibrary, limit = 5)
    }

    fun applyMeal(meal: Meal, source: String, replaceName: Boolean) {
        if (replaceName) name = meal.name
        selectedMeal = meal
        selectedSource = source
        manualOverridden = false
        energyIsKj = false
        kcal100Text = formatCompactDecimal(meal.energyKcal100)
        protein100Text = formatCompactDecimal(meal.proteins100)
        fat100Text = formatCompactDecimal(meal.fat100)
        carbs100Text = formatCompactDecimal(meal.carbohydrates100)
        saveToLibrary = false
        saveError = null
    }

    fun onNameChanged(raw: String) {
        name = raw
        saveError = null
        val trimmed = raw.trim()
        nameChanged = trimmed != originalName
        if (trimmed.isEmpty()) {
            selectedMeal = null
            selectedSource = null
            return
        }
        val (matched, source) = IngredientParser.resolveFood(trimmed, foodLibrary)
        if (matched != null && source != null) {
            applyMeal(matched, source, replaceName = false)
        } else {
            selectedMeal = null
            selectedSource = null
            if (nameChanged || !isEdit) {
                kcal100Text = ""
                protein100Text = ""
                fat100Text = ""
                carbs100Text = ""
                showManualFields = true
                saveToLibrary = onSaveCustomFood != null
            }
        }
    }

    val weightG = weightText.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    val rawEnergy100 = kcal100Text.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
    val kcal100 = rawEnergy100?.let { if (energyIsKj) UnitCalc.kjToKcal(it) else it }
    val protein100 = protein100Text.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    val fat100 = fat100Text.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    val carbs100 = carbs100Text.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    val canSave = name.trim().isNotEmpty() && weightG != null && kcal100 != null && !saving
    val previewKcal = if (weightG != null && kcal100 != null) kcal100 * weightG / 100.0 else null
    val saveFailText = tr("保存到食物库失败，请重试", "Failed to save to library")

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(
                if (isEdit) tr("修改识别项", "Edit Item") else tr("添加食材", "Add Ingredient"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = ::onNameChanged,
                    label = { Text(tr("食材名称", "Ingredient name")) },
                    placeholder = {
                        Text(
                            text = tr("如：娃娃菜、鸡胸肉", "e.g., baby cabbage"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    trailingIcon = {
                        if (name.isNotEmpty()) {
                            IconButton(onClick = { onNameChanged("") }) {
                                Icon(Icons.Filled.Close, contentDescription = tr("清空", "Clear"), modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                // Match status hint
                val trimmedName = name.trim()
                if (selectedMeal != null && selectedSource != null) {
                    Text(
                        text = tr(
                            "已引用「${selectedMeal!!.name}」($selectedSource) · ${formatCompactDecimal(selectedMeal!!.energyKcal100)} kcal/100g",
                            "Matched ${selectedMeal!!.name} ($selectedSource) · ${formatCompactDecimal(selectedMeal!!.energyKcal100)} kcal/100g"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (trimmedName.isNotEmpty() && (nameChanged || !isEdit)) {
                    Text(
                        text = tr(
                            "食物库未找到「$trimmedName」，请点选候选或手动填写热量并建立",
                            "\"$trimmedName\" not found. Pick a match or enter calories manually."
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // Candidate list from personal + reference + offline pantry
                if (candidates.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = tr("食物库匹配候选", "Matches from Food Library"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        candidates.forEach { (meal, source) ->
                            val isSelected = selectedMeal?.name == meal.name
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { applyMeal(meal, source, replaceName = true) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = meal.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "$source · 碳${formatCompactDecimal(meal.carbohydrates100)} 脂${formatCompactDecimal(meal.fat100)} 蛋${formatCompactDecimal(meal.proteins100)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "${formatCompactDecimal(meal.energyKcal100)} kcal/100g",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it },
                    label = { Text(tr("重量（克）", "Weight (g)")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                TextButton(
                    onClick = { showManualFields = !showManualFields },
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp)
                ) {
                    Icon(
                        if (showManualFields) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        tr("手动填写 / 调整每100g营养值", "Manual nutrition per 100g"),
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                if (showManualFields) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = kcal100Text,
                            onValueChange = {
                                kcal100Text = it
                                manualOverridden = true
                                if (selectedSource != "个人食物库" && onSaveCustomFood != null) {
                                    saveToLibrary = true
                                }
                            },
                            label = {
                                Text(
                                    if (energyIsKj) tr("每100g热量 (kJ)", "Energy /100g (kJ)")
                                    else tr("每100g热量 (kcal)", "Calories /100g (kcal)")
                                )
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = energyIsKj,
                            onClick = {
                                val nextKj = !energyIsKj
                                val v = kcal100Text.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
                                if (v != null) {
                                    kcal100Text = formatCompactDecimal(
                                        if (nextKj) UnitCalc.kcalToKj(v) else UnitCalc.kjToKcal(v)
                                    )
                                }
                                energyIsKj = nextKj
                            },
                            label = { Text(if (energyIsKj) tr("改千卡", "kcal") else tr("改千焦", "kJ")) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = carbs100Text,
                            onValueChange = { carbs100Text = it; manualOverridden = true },
                            label = { Text(tr("碳水g", "Carbs")) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = fat100Text,
                            onValueChange = { fat100Text = it; manualOverridden = true },
                            label = { Text(tr("脂肪g", "Fat")) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = protein100Text,
                            onValueChange = { protein100Text = it; manualOverridden = true },
                            label = { Text(tr("蛋白g", "Protein")) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (onSaveCustomFood != null && (manualOverridden || (selectedMeal == null && (nameChanged || !isEdit)))) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { saveToLibrary = !saveToLibrary },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = saveToLibrary,
                            onCheckedChange = { saveToLibrary = it }
                        )
                        Text(
                            text = tr("同时建立到个人食物库（下次自动引用）", "Save to personal food library"),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                if (previewKcal != null && weightG != null) {
                    Text(
                        text = tr(
                            "本项折算：${weightG.roundToInt()}g ≈ ${UnitCalc.formatEnergy(previewKcal, useKj)}",
                            "Item total: ${weightG.roundToInt()}g ≈ ${UnitCalc.formatEnergy(previewKcal, useKj)}"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                saveError?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(tr("取消", "Cancel"))
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    val trimmed = name.trim()
                    val safeWeight = weightG ?: return@Button
                    val safeKcal100 = kcal100 ?: return@Button
                    val factor = safeWeight / 100.0
                    val chosen = selectedMeal
                    val resultItem = if (chosen != null && !manualOverridden) {
                        IngredientParser.foodItemFromMeal(chosen, safeWeight, dish = initialItem?.dish)
                    } else if (!nameChanged && !manualOverridden && initialItem != null) {
                        val ratio = if (initialItem.weightG > 0) safeWeight / initialItem.weightG else 1.0
                        initialItem.copy(
                            name = trimmed,
                            weightG = safeWeight,
                            calories = initialItem.calories * ratio,
                            protein = initialItem.protein * ratio,
                            fat = initialItem.fat * ratio,
                            carbs = initialItem.carbs * ratio,
                            fiberG = initialItem.fiberG?.times(ratio),
                            sugarsG = initialItem.sugarsG?.times(ratio),
                            saturatedFatG = initialItem.saturatedFatG?.times(ratio),
                            sodiumMg = initialItem.sodiumMg?.times(ratio),
                            cholesterolMg = initialItem.cholesterolMg?.times(ratio)
                        )
                    } else {
                        NutritionResult.FoodItem(
                            name = trimmed,
                            weightG = safeWeight,
                            calories = safeKcal100 * factor,
                            protein = protein100 * factor,
                            fat = fat100 * factor,
                            carbs = carbs100 * factor,
                            dish = initialItem?.dish
                        )
                    }

                    val shouldSaveToLib = saveToLibrary && onSaveCustomFood != null &&
                        (manualOverridden || (chosen == null && (nameChanged || !isEdit)))
                    if (shouldSaveToLib) {
                        saving = true
                        saveError = null
                        val newMeal = Meal(
                            name = trimmed,
                            source = MealSource.CUSTOM,
                            energyKcal100 = safeKcal100,
                            carbohydrates100 = carbs100,
                            fat100 = fat100,
                            proteins100 = protein100
                        )
                        scope.launch {
                            val saved = onSaveCustomFood.invoke(newMeal)
                            saving = false
                            if (saved.isSuccess) {
                                onSave(resultItem)
                            } else {
                                saveError = saveFailText
                            }
                        }
                    } else {
                        onSave(resultItem)
                    }
                }
            ) {
                Text(
                    if (saving) tr("保存中…", "Saving…")
                    else if (isEdit) tr("应用修改", "Apply")
                    else tr("添加", "Add")
                )
            }
        }
    )
}

/**
 * Water timeline & custom amount dialog.
 */
@Composable
fun WaterDetailDialog(
    entries: List<WaterIntake>,
    goalMl: Int,
    quickAmounts: List<Int>,
    onAddWater: (Int) -> Unit,
    onDeleteEntry: (WaterIntake) -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = LocalUseDarkTheme.current
    val waterColor = if (isDark) WaterColorDark else WaterColor
    val totalMl = entries.sumOf { it.amountMl }
    var customMl by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.WaterDrop, null, tint = waterColor)
                Text(tr("饮水记录 ($totalMl / ${goalMl}ml)", "Water Intake ($totalMl / ${goalMl}ml)"), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = tr("快速记录", "Quick Log"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickAmounts.forEach { amount ->
                        FilledTonalButton(
                            onClick = { onAddWater(amount) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("+${amount}ml")
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customMl,
                        onValueChange = { customMl = it },
                        label = { Text(tr("自定义 ml", "Custom ml")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            customMl.toIntOrNull()?.takeIf { it in 10..5000 }?.let {
                                onAddWater(it)
                                customMl = ""
                            }
                        },
                        enabled = customMl.toIntOrNull()?.let { it in 10..5000 } == true
                    ) {
                        Text(tr("添加", "Add"))
                    }
                }

                HorizontalDivider()

                if (entries.isEmpty()) {
                    Text(
                        text = tr("暂无饮水记录", "No water logs today"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = tr("今日明细", "Today's Entries"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    entries.sortedByDescending { it.dateTime }.forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${entry.dateTime.format(DateTimeFormatter.ofPattern("HH:mm"))}  ·  +${entry.amountMl} ml",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            IconButton(
                                onClick = { onDeleteEntry(entry) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    Icons.Filled.DeleteOutline,
                                    contentDescription = tr("删除", "Delete"),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("关闭", "Close")) }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}
