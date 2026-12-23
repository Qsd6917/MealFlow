package com.example.nutritracker.feature.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.nutritracker.feature.camera.NutritionResult
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.nutritracker.ui.components.*
import com.example.nutritracker.ui.theme.*
import com.example.nutritracker.util.DriReference
import com.example.nutritracker.util.LocalIsChinese
import com.example.nutritracker.util.MicronutrientKey
import com.example.nutritracker.util.UnitCalc
import com.example.nutritracker.util.tr
import java.io.File
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(
    onNavigateToWeightHistory: () -> Unit,
    onNavigateToSources: () -> Unit,
    onNavigateToEdit: (intakeId: Long, mealId: Long, intakeTypeId: Int, dateEpoch: Long) -> Unit = { _, _, _, _ -> },
    onNavigateToDate: (dateEpoch: Long) -> Unit = {},
    vm: AnalyticsViewModel = hiltViewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val reviewState by vm.reviewState.collectAsStateWithLifecycle()
    var selectedPhotoIndex by remember { mutableStateOf<Int?>(null) }
    var previewPhotoPath by remember { mutableStateOf<String?>(null) }
    val isZh = LocalIsChinese.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            vm.onResumed()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Dimens.ContentPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.CardSpacing),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
    ) {
        item(key = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = tr("趋势分析", "Analytics"),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AnalyticsRange.entries.forEachIndexed { idx, r ->
                        SegmentedButton(
                            selected = state.range == r,
                            onClick = { vm.selectRange(r) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = AnalyticsRange.entries.size)
                        ) {
                            Text(
                                text = r.displayLabel(isZh),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Streak & Period Summary
        item(key = "summary_metrics") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryStatCard(
                    icon = Icons.Filled.LocalFireDepartment,
                    title = tr("连续打卡", "Log Streak"),
                    value = if (isZh) "${state.streakDays} 天" else "${state.streakDays}d",
                    subtitle = if (isZh) {
                        "周期已记 ${state.loggedDaysCount}/${state.range.days} 天"
                    } else {
                        "Logged ${state.loggedDaysCount}/${state.range.days} days"
                    },
                    modifier = Modifier.weight(1f)
                )
                SummaryStatCard(
                    icon = Icons.Filled.Restaurant,
                    title = tr("日均摄入", "Daily Avg"),
                    value = if (state.loggedDaysCount == 0) "—" else UnitCalc.formatEnergy(state.avgIntakeKcal, state.useKj),
                    subtitle = if (state.avgGoalKcal == 0.0) "尚未设置目标" else tr(
                        "日均目标 ${UnitCalc.formatEnergy(state.avgGoalKcal, state.useKj)}",
                        "Avg goal ${UnitCalc.formatEnergy(state.avgGoalKcal, state.useKj)}"
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Calorie Bar Chart
        item(key = "calorie_bar_chart") {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier.padding(Dimens.CardInnerPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = state.range.chartTitle(isZh),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (state.loggedDaysCount == 0) Text("记下第一餐后，在这里回看变化。") else CalorieBarChart(
                        points = state.caloriePoints,
                        useKj = state.useKj
                    )
                }
            }
        }

        // Macro Donut Chart
        item(key = "macro_donut") {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier.padding(Dimens.CardInnerPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = tr("日均宏量供能比", "Avg Macro Breakdown"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    MacroDonutChart(
                        carbsG = state.avgCarbsG,
                        fatG = state.avgFatG,
                        proteinG = state.avgProteinG
                    )
                }
            }
        }

        // Weight Trend Chart
        item(key = "weight_chart") {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier.padding(Dimens.CardInnerPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr(
                                "体重变化趋势 (近${state.weightWindowDays}天)",
                                "Weight Trend (${state.weightWindowDays} Days)"
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = onNavigateToWeightHistory) {
                            Text(tr("管理记录", "Manage"))
                        }
                    }

                    if (state.weightAvgDeltaKg != null && state.avgGoalKcal > 0 && state.loggedDaysCount > 0) {
                        val deltaDisplay = if (state.usesImperial) {
                            "${String.format(java.util.Locale.US, "%+.1f", UnitCalc.kgToLbs(state.weightAvgDeltaKg!!))} lbs"
                        } else {
                            "${String.format(java.util.Locale.US, "%+.1f", state.weightAvgDeltaKg!!)} kg"
                        }
                        val energyDiff = state.avgIntakeKcal - state.avgGoalKcal
                        val energyDiffDisplay = "${if (energyDiff >= 0) "+" else "-"}${UnitCalc.formatEnergy(kotlin.math.abs(energyDiff), state.useKj)}"
                        Text(
                            text = tr(
                                "7日均重 $deltaDisplay · 日均较目标 $energyDiffDisplay",
                                "7d avg $deltaDisplay · Daily vs goal $energyDiffDisplay"
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (state.weightPoints.isEmpty()) {
                        Text(
                            text = tr(
                                "暂无体重日志，点击“管理记录”补充体重历史",
                                "No weight logs yet — tap Manage to add weight history"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        WeightLineChart(
                            points = state.weightPoints,
                            targetWeightKg = state.targetWeightKg,
                            useImperial = state.usesImperial
                        )
                    }
                }
            }
        }

        // Period Average DRI Micronutrients
        item(key = "micro_summary") {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier.padding(Dimens.CardInnerPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("日均关键营养素 (DRI)", "Daily Avg Nutrients (DRI)"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = onNavigateToSources, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = tr("科学依据", "Scientific sources"), modifier = Modifier.size(18.dp))
                        }
                    }
                    val micros = state.periodAvgMicros
                    val items = listOf(
                        Triple(MicronutrientKey.FIBER, micros.fiberG, DriReference.getReferenceAmount(MicronutrientKey.FIBER, state.user)),
                        Triple(MicronutrientKey.SUGARS, micros.sugarsG, DriReference.getReferenceAmount(MicronutrientKey.SUGARS, state.user)),
                        Triple(MicronutrientKey.SATURATED_FAT, micros.saturatedFatG, DriReference.getReferenceAmount(MicronutrientKey.SATURATED_FAT, state.user)),
                        Triple(MicronutrientKey.SODIUM, micros.sodiumMg, DriReference.getReferenceAmount(MicronutrientKey.SODIUM, state.user)),
                        Triple(MicronutrientKey.CHOLESTEROL, micros.cholesterolMg, DriReference.getReferenceAmount(MicronutrientKey.CHOLESTEROL, state.user))
                    )
                    items.forEach { (key, avgVal, ref) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(key.displayLabel(isZh), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${UnitCalc.formatDecimal(avgVal, if (avgVal >= 10) 0 else 1)} / ${ref.roundToInt()} ${key.unit}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (key.excessMatters && avgVal > ref) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Fingerprint-cached AI Review
        item(key = "ai_review_card") {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation),
                shape = MaterialTheme.shapes.large
            ) {
                Column(
                    modifier = Modifier.padding(Dimens.CardInnerPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(
                                text = tr("AI 饮食复盘", "AI Nutrition Review"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FilledTonalButton(
                            onClick = { vm.generateAiReview(forceRefresh = reviewState.text != null) },
                            enabled = !reviewState.isLoading && state.loggedDaysCount > 0,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            if (reviewState.isLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Text(
                                    if (reviewState.text != null) tr("重新生成", "Regenerate") else tr("生成复盘", "Review"),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    when {
                        reviewState.text != null -> {
                            Text(
                                text = reviewState.text!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (reviewState.fromCache) {
                                    tr("数据未变，已复用本地缓存（未重复消耗 Token）", "Cached review reused (data unchanged)")
                                } else {
                                    tr("已按当前周期数据指纹缓存，数据变更前不重复请求", "Cached by data fingerprint")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        reviewState.error != null -> {
                            Text(
                                text = reviewState.error!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> {
                            Text(
                                text = tr("基于本周期汇总生成 3 条饮食点评，数据未变更时自动复用缓存。", "Generates 3 concise insights cached by data fingerprint."),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Meal Photo Gallery (shown when photos exist)
        if (state.mealPhotos.isNotEmpty()) {
            item(key = "meal_photo_gallery") {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(Dimens.CardInnerPadding),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(
                                text = tr("餐食相册 (${state.mealPhotos.size})", "Meal Gallery (${state.mealPhotos.size})"),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(state.mealPhotos, key = { _, item -> item.intakeId }) { index, photo ->
                                Column(
                                    modifier = Modifier
                                        .width(96.dp)
                                        .clickable { selectedPhotoIndex = index },
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(File(photo.imagePath))
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = photo.mealName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(96.dp)
                                            .clip(MaterialTheme.shapes.medium)
                                    )
                                    Text(
                                        text = photo.mealName,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${photo.dateTime.monthValue}/${photo.dateTime.dayOfMonth} · ${UnitCalc.formatEnergy(photo.kcal, state.useKj)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedPhotoIndex?.let { initialIdx ->
        if (state.mealPhotos.isNotEmpty()) {
            MealPhotoDetailDialog(
                photos = state.mealPhotos,
                initialIndex = initialIdx.coerceIn(0, state.mealPhotos.lastIndex),
                useKj = state.useKj,
                onDismiss = { selectedPhotoIndex = null },
                onZoomImage = { path -> previewPhotoPath = path },
                onViewDate = { photo ->
                    selectedPhotoIndex = null
                    onNavigateToDate(photo.dateTime.toLocalDate().toEpochDay())
                },
                onEdit = { photo ->
                    selectedPhotoIndex = null
                    onNavigateToEdit(
                        photo.intakeId,
                        photo.mealId,
                        photo.intakeType.ordinal,
                        photo.dateTime.toLocalDate().toEpochDay()
                    )
                }
            )
        }
    }

    previewPhotoPath?.let { path ->
        FullScreenImageDialog(imagePath = path, onDismiss = { previewPhotoPath = null })
    }
}

@Composable
private fun MealPhotoDetailDialog(
    photos: List<MealPhotoItem>,
    initialIndex: Int,
    useKj: Boolean,
    onDismiss: () -> Unit,
    onZoomImage: (String) -> Unit,
    onViewDate: (MealPhotoItem) -> Unit,
    onEdit: (MealPhotoItem) -> Unit
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(initialPage = initialIndex, pageCount = { photos.size })
    val currentPhoto = photos.getOrNull(pagerState.currentPage) ?: return
    val gson = remember { Gson() }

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
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr(
                            "餐食详情 · ${pagerState.currentPage + 1}/${photos.size}",
                            "Meal Detail · ${pagerState.currentPage + 1}/${photos.size}"
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = tr("关闭", "Close"))
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                ) { page ->
                    val photo = photos[page]
                    val parsedItems = remember(photo.intakeId, photo.foodItemsJson) {
                        photo.foodItemsJson?.let { json ->
                            runCatching {
                                val t = object : TypeToken<List<NutritionResult.FoodItem>>() {}.type
                                gson.fromJson<List<NutritionResult.FoodItem>>(json, t)
                            }.getOrNull().orEmpty()
                        }.orEmpty()
                    }
                    val itemScale = photo.itemScale

                    val carbKcal = (photo.carbsG * 4.0).coerceAtLeast(0.0)
                    val fatKcal = (photo.fatG * 9.0).coerceAtLeast(0.0)
                    val proteinKcal = (photo.proteinG * 4.0).coerceAtLeast(0.0)
                    val macroKcalTotal = (carbKcal + fatKcal + proteinKcal).takeIf { it > 0.0 } ?: 1.0

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(210.dp)
                                .clip(MaterialTheme.shapes.large)
                                .clickable { onZoomImage(photo.imagePath) }
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(File(photo.imagePath))
                                    .crossfade(true)
                                    .build(),
                                contentDescription = photo.mealName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = tr("点击放大", "Tap to zoom"),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = photo.mealName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${mealTypeLabel(photo.intakeType)} · " +
                                    "${photo.dateTime.monthValue}月${photo.dateTime.dayOfMonth}日 " +
                                    String.format("%02d:%02d", photo.dateTime.hour, photo.dateTime.minute) +
                                    " · ${photo.amountLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            shape = MaterialTheme.shapes.large
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = UnitCalc.formatEnergy(photo.kcal, useKj),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                // Macro energy share bar
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                ) {
                                    val cFrac = (carbKcal / macroKcalTotal).toFloat().coerceAtLeast(0.01f)
                                    val fFrac = (fatKcal / macroKcalTotal).toFloat().coerceAtLeast(0.01f)
                                    val pFrac = (proteinKcal / macroKcalTotal).toFloat().coerceAtLeast(0.01f)
                                    Box(Modifier.weight(cFrac).fillMaxHeight().background(MaterialTheme.colorScheme.tertiary))
                                    Box(Modifier.weight(fFrac).fillMaxHeight().background(MaterialTheme.colorScheme.secondary))
                                    Box(Modifier.weight(pFrac).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        tr(
                                            "碳水 ${UnitCalc.formatDecimal(photo.carbsG, 1)}g (${(carbKcal * 100 / macroKcalTotal).roundToInt()}%)",
                                            "Carbs ${UnitCalc.formatDecimal(photo.carbsG, 1)}g"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        tr(
                                            "脂肪 ${UnitCalc.formatDecimal(photo.fatG, 1)}g (${(fatKcal * 100 / macroKcalTotal).roundToInt()}%)",
                                            "Fat ${UnitCalc.formatDecimal(photo.fatG, 1)}g"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        tr(
                                            "蛋白 ${UnitCalc.formatDecimal(photo.proteinG, 1)}g (${(proteinKcal * 100 / macroKcalTotal).roundToInt()}%)",
                                            "Protein ${UnitCalc.formatDecimal(photo.proteinG, 1)}g"
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        if (parsedItems.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = tr("食材明细 (${parsedItems.size} 项)", "Ingredients (${parsedItems.size})"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                parsedItems.forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (item.weightG > 0.0) {
                                                "${item.name} · ${(item.weightG * itemScale).roundToInt()}g"
                                            } else {
                                                item.name
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.weightG > 0.0) {
                                            Text(
                                                text = UnitCalc.formatEnergy(item.calories * itemScale, useKj),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (photos.size > 1) {
                    Text(
                        text = tr("左右滑动切换上一张 / 下一张", "Swipe left/right to browse photos"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onViewDate(currentPhoto) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tr("查看当天", "View Day"))
                    }
                    Button(
                        onClick = { onEdit(currentPhoto) },
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("编辑记录", "Edit Entry"))
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
