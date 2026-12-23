package com.example.nutritracker.feature.home

import android.widget.Toast
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import com.example.nutritracker.navigation.Screen
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.nutritracker.feature.meal.parts
import com.example.nutritracker.feature.meal.ingredientScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.example.nutritracker.data.dao.IntakeWithMeal
import com.example.nutritracker.data.entity.IntakeType
import com.example.nutritracker.feature.camera.AnalysisTask
import com.example.nutritracker.feature.camera.TaskStatus
import com.example.nutritracker.ui.components.*
import com.example.nutritracker.ui.theme.*
import com.example.nutritracker.util.UnitCalc
import com.example.nutritracker.util.tr
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    openTab: (String) -> Unit,
    setup: () -> Unit,
    onNavigateToAddMeal: (Int, Long) -> Unit,
    onNavigateToAddActivity: (Long) -> Unit,
    onNavigateToSources: () -> Unit,
    onNavigateToCamera: (Int, Long) -> Unit,
    onNavigateToEdit: (Long, Long, Int, Long) -> Unit,
    onNavigateToLibrary: (Int, Long) -> Unit,
    rootNavController: NavController,
    vm: HomeViewModel = hiltViewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val foodLibrary by vm.foodLibrary.collectAsStateWithLifecycle()
    val aiTasks by vm.aiTasks.collectAsStateWithLifecycle()
    val aiActiveCount by vm.aiActiveCount.collectAsStateWithLifecycle()
    val pendingConfirmTasks by vm.aiPendingConfirmTasks.collectAsStateWithLifecycle()
    val failedTasks by vm.aiFailedTasks.collectAsStateWithLifecycle()
    val aiAnalysisError by vm.aiAnalysisError.collectAsStateWithLifecycle()
    val aiSuccessEvent by vm.aiSuccessEvent.collectAsStateWithLifecycle(initialValue = null)

    var showTextAiDialog by remember { mutableStateOf(false) }
    var showWaterDetail by remember { mutableStateOf(false) }
    var reviewingTask by remember { mutableStateOf<AnalysisTask?>(null) }

    val context = LocalContext.current

    // Auto-present review sheet when a new pending AI task arrives
    val firstPendingId = pendingConfirmTasks.firstOrNull()?.id
    LaunchedEffect(firstPendingId) {
        if (firstPendingId != null && reviewingTask == null) {
            reviewingTask = pendingConfirmTasks.firstOrNull()
        }
    }

    val selectedImageUrisStr = rootNavController.currentBackStackEntry?.savedStateHandle
        ?.getStateFlow<String?>("selected_image_uris", null)?.collectAsStateWithLifecycle()
    val selectedImageNotes = rootNavController.currentBackStackEntry?.savedStateHandle
        ?.getStateFlow<String?>("selected_image_notes", null)?.collectAsStateWithLifecycle()
    val returnedIntakeTypeId = rootNavController.currentBackStackEntry?.savedStateHandle
        ?.getStateFlow<Int>("intake_type_id", 0)?.collectAsStateWithLifecycle()
    val returnedDateEpochDay = rootNavController.currentBackStackEntry?.savedStateHandle
        ?.getStateFlow<Long?>("selected_date", null)?.collectAsStateWithLifecycle()

    LaunchedEffect(selectedImageUrisStr?.value) {
        val urisJson = selectedImageUrisStr?.value
        if (!urisJson.isNullOrBlank()) {
            val tId = returnedIntakeTypeId?.value ?: 0
            val intakeType = IntakeType.entries.getOrElse(tId) { IntakeType.BREAKFAST }
            val notes = selectedImageNotes?.value ?: ""
            val dateEpochDay = returnedDateEpochDay?.value ?: state.logicalToday.toEpochDay()
            val date = LocalDate.ofEpochDay(dateEpochDay)
            rootNavController.currentBackStackEntry?.savedStateHandle?.remove<String>("selected_image_uris")
            rootNavController.currentBackStackEntry?.savedStateHandle?.remove<String>("selected_image_notes")
            rootNavController.currentBackStackEntry?.savedStateHandle?.remove<Int>("intake_type_id")
            rootNavController.currentBackStackEntry?.savedStateHandle?.remove<Long>("selected_date")
            try {
                val listType = object : TypeToken<List<String>>() {}.type
                val uriStrings: List<String> = Gson().fromJson(urisJson, listType)
                val uris = uriStrings.map { android.net.Uri.parse(it) }
                vm.analyzeAndCreateMeals(context, uris, intakeType, notes, date)
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(aiSuccessEvent) {
        aiSuccessEvent?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(aiAnalysisError) {
        aiAnalysisError?.let { err ->
            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
            vm.clearAiError()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            vm.onResumed()
        }
    }

    var expanded by rememberSaveable { mutableStateOf(false) }
    var collapsedSections by rememberSaveable { mutableStateOf((1 shl IntakeType.suggestForTime().ordinal).inv()) }
    val logicalEpoch = state.logicalToday.toEpochDay()

    Box(modifier = Modifier.fillMaxSize()) {
        if (state.isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(48.dp), color = MaterialTheme.colorScheme.primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Dimens.ContentPadding,
                    end = Dimens.ContentPadding,
                    top = 8.dp,
                    bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.CardSpacing)
            ) {
                item("today") {
                    val date = state.logicalToday
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(7.dp), color = Color(0xFF126B50)) {
                            Image(androidx.compose.ui.res.painterResource(com.example.nutritracker.R.drawable.ic_launcher_foreground),
                                null, Modifier.size(34.dp).graphicsLayer(scaleX = 1.505f, scaleY = 1.505f))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(tr("食序", "MealFlow"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(4.dp))
                        IconButton(
                            onClick = { vm.shiftDate(-1) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.ChevronLeft,
                                contentDescription = tr("前一天", "Previous day"),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = "${date.monthValue}月${date.dayOfMonth}日",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { openTab(Screen.Diary.route) }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                        IconButton(
                            onClick = { vm.shiftDate(1) },
                            enabled = !state.isToday,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = tr("后一天", "Next day"),
                                modifier = Modifier.size(20.dp),
                                tint = if (state.isToday) {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                                } else {
                                    LocalContentColor.current
                                }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { if (state.user == null) setup() else openTab(Screen.Profile.route) }) {
                            Icon(Icons.Default.Person, "个人目标")
                        }
                        IconButton(onClick = { openTab(Screen.Settings.route) }) {
                            Icon(Icons.Default.Settings, "设置")
                        }
                    }
                }
                item("energy") { EnergyPanel(state, setup) }
                item("meals") {
                    val date = state.logicalToday
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (state.isToday) "今日饮食" else "${date.monthValue}月${date.dayOfMonth}日饮食",
                            Modifier.weight(1f),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (!state.isToday) {
                            TextButton(onClick = { vm.goToToday() }) {
                                Text("回今天")
                            }
                        }
                        TextButton(onClick = { onNavigateToLibrary(IntakeType.suggestForTime().ordinal, logicalEpoch) }) {
                            Text("食物库  ›")
                        }
                    }
                }
                // 四餐分区
                var animIdx = 3
                IntakeType.entries.forEach { type ->
                    val section = state.mealSections.find { it.type == type }
                    val sectionItems = section?.items.orEmpty()
                    val headerIdx = animIdx++
                    val collapseBit = 1 shl type.ordinal
                    val collapsed = (collapsedSections and collapseBit) != 0

                    item(key = "meal_header_$type") {
                        StaggeredFadeIn(index = headerIdx) {
                            MealSectionHeader(
                                type = type,
                                totalKcal = section?.totalKcal ?: 0.0,
                                itemCount = sectionItems.size,
                                collapsed = collapsed,
                                useKj = state.useKj,
                                onToggle = { collapsedSections = collapsedSections xor collapseBit },
                                onAddClick = { onNavigateToAddMeal(type.ordinal, logicalEpoch) },
                                onCameraClick = { onNavigateToCamera(type.ordinal, logicalEpoch) }
                            )
                        }
                    }

                    if (sectionItems.isNotEmpty() && !collapsed) {
                        val itemsStartIdx = animIdx
                        itemsIndexed(sectionItems, key = { _, item -> "intake_${item.intake.id}" }) { index, item ->
                            StaggeredFadeIn(
                                modifier = Modifier.animateItem(),
                                index = itemsStartIdx + index
                            ) {
                                MealIntakeItem(
                                    item = item,
                                    useKj = state.useKj,
                                    onEdit = {
                                        onNavigateToEdit(
                                            item.intake.id,
                                            item.meal.id,
                                            type.ordinal,
                                            logicalEpoch
                                        )
                                    },
                                    onDelete = { vm.deleteIntake(item.intake) }
                                )
                            }
                        }
                        animIdx += sectionItems.size
                    }
                }

                item("extras") {
                    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (expanded) "收起饮水与运动" else "饮水与运动  ＋")
                    }
                }
                if (expanded) {
                // 饮水
                item(key = "water") {
                    StaggeredFadeIn(index = 2) {
                        WaterCard(
                            currentMl = state.waterMl,
                            goalMl = state.waterGoalMl,
                            quickAmounts = state.waterQuickAmounts,
                            onAddAmount = { vm.addWater(it) },
                            onUndo = { vm.undoLastWaterIntake() },
                            onOpenDetail = { showWaterDetail = true }
                        )
                    }
                }

                // 体育活动
                val activityHeaderIdx = animIdx++
                item(key = "activity_header") {
                    StaggeredFadeIn(index = activityHeaderIdx) {
                        ActivitySectionHeader(
                            totalKcal = state.activities.sumOf { it.burnedKcal },
                            useKj = state.useKj,
                            onAddClick = { onNavigateToAddActivity(logicalEpoch) }
                        )
                    }
                }

                if (state.activities.isNotEmpty()) {
                    val activityStartIdx = animIdx
                    itemsIndexed(state.activities, key = { _, activity -> "activity_${activity.id}" }) { index, activity ->
                        StaggeredFadeIn(
                            modifier = Modifier.animateItem(),
                            index = activityStartIdx + index
                        ) {
                            ActivityItem(
                                activity = activity,
                                useKj = state.useKj,
                                onDelete = { vm.deleteActivity(activity) }
                            )
                        }
                    }
                }
                }
            }
        }

        // 非阻塞 AI 后台分析队列条 & 待确认/重试引导
        AiFloatingQueueBanner(
            activeCount = aiActiveCount,
            firstActiveTask = aiTasks.firstOrNull {
                it.status == TaskStatus.PENDING || it.status == TaskStatus.ANALYZING
            },
            pendingConfirmTasks = pendingConfirmTasks,
            failedTasks = failedTasks,
            onCancelActive = { vm.cancelAiTask(it) },
            onReviewPending = { reviewingTask = it },
            onRetryFailed = { vm.retryAiTask(it) },
            onDismissFailed = { vm.dismissAiTask(it) },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }

    if (showTextAiDialog) {
        QuickAiTextLogDialog(
            initialType = IntakeType.suggestForTime(),
            onDismiss = { showTextAiDialog = false },
            onSubmit = { desc, type ->
                vm.analyzeTextMeal(desc, type)
                showTextAiDialog = false
            }
        )
    }

    if (showWaterDetail) {
        WaterDetailDialog(
            entries = state.waterEntries,
            goalMl = state.waterGoalMl,
            quickAmounts = state.waterQuickAmounts,
            onAddWater = { vm.addWater(it) },
            onDeleteEntry = { vm.deleteWaterEntry(it) },
            onDismiss = { showWaterDetail = false }
        )
    }

    reviewingTask?.let { task ->
        AiResultReviewDialog(
            task = task,
            useKj = state.useKj,
            foodLibrary = foodLibrary,
            onSaveCustomFood = { vm.saveCustomFood(it) },
            onDismiss = { reviewingTask = null },
            onDiscard = {
                vm.dismissAiTask(task.id)
                reviewingTask = null
            },
            onConfirm = { mealName, type, date, mult, items, fallback, thumb ->
                vm.confirmAiTask(task.id, mealName, type, date, mult, items, fallback, thumb)
                reviewingTask = null
            }
        )
    }
}

@Composable
private fun MealSectionHeader(
    type: IntakeType,
    totalKcal: Double,
    itemCount: Int,
    collapsed: Boolean,
    useKj: Boolean,
    onToggle: () -> Unit,
    onAddClick: () -> Unit,
    onCameraClick: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .bounceClick { if (itemCount > 0) onToggle() else onAddClick() },
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevationLow),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.CardInnerPaddingCompact, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                mealTypeIcon(type),
                contentDescription = null,
                modifier = Modifier.size(Dimens.IconSizeMedium),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = mealTypeLabel(type),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (totalKcal > 0) {
                Text(
                    text = UnitCalc.formatEnergy(totalKcal, useKj),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(8.dp))
            }
            if (itemCount > 0) {
                Icon(
                    imageVector = if (collapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                    contentDescription = if (collapsed) tr("展开", "Expand") else tr("收起", "Collapse"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(2.dp))
            }
            IconButton(onClick = onCameraClick, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Filled.CameraAlt,
                    contentDescription = tr("拍照识别", "Photo scan"),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            FilledIconButton(
                onClick = onAddClick,
                modifier = Modifier.size(32.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Icon(Icons.Filled.Add, contentDescription = tr("添加食物", "Add food"), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ActivitySectionHeader(
    totalKcal: Double,
    useKj: Boolean,
    onAddClick: () -> Unit
) {
    val burnColor = if (LocalUseDarkTheme.current) BurnColorDark else BurnColor
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .bounceClick { onAddClick() },
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevationLow),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.CardInnerPaddingCompact, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.AutoMirrored.Filled.DirectionsRun,
                contentDescription = null,
                modifier = Modifier.size(Dimens.IconSizeMedium),
                tint = burnColor
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = tr("体育活动", "Activities"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (totalKcal > 0) {
                Text(
                    text = UnitCalc.formatEnergy(totalKcal, useKj),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(8.dp))
            }
            FilledIconButton(
                onClick = onAddClick,
                modifier = Modifier.size(32.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Icon(Icons.Filled.Add, contentDescription = tr("添加活动", "Add activity"), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun MealIntakeItem(
    item: IntakeWithMeal,
    useKj: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val intake = item.intake
    val meal = item.meal
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showFullScreenImage by remember { mutableStateOf<String?>(null) }
    val kcal = meal.energyKcal100 * intake.amount / 100.0

    val parts=remember(meal.foodItemsJson) { meal.parts() }
    val factor = meal.ingredientScale(intake.amount, parts)
    var details by rememberSaveable(intake.id) { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if(parts.isEmpty()) onEdit() else details=!details },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Dimens.CardInnerPaddingCompact, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val thumbnailPath = meal.localImagePath
            if (thumbnailPath != null && File(thumbnailPath).exists()) {
                Image(
                    painter = rememberAsyncImagePainter(
                        ImageRequest.Builder(LocalContext.current)
                            .data(File(thumbnailPath))
                            .crossfade(true)
                            .build()
                    ),
                    contentDescription = null,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showFullScreenImage = thumbnailPath },
                    contentScale = ContentScale.Crop
                )
                Spacer(Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = meal.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if(parts.isNotEmpty()) "${parts.size} 种食材 · ${(factor*100).roundToInt()}% "+if(details) "⌃" else "⌄"
                        else "${intake.amount.roundToInt()}${intake.unit}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = UnitCalc.formatEnergy(kcal, useKj),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.padding(start = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompactIconAction(
                    icon = Icons.Filled.Edit,
                    contentDescription = tr("编辑", "Edit"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = onEdit
                )
                CompactIconAction(
                    icon = Icons.Filled.Close,
                    contentDescription = tr("删除", "Delete"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    onClick = { showDeleteConfirm = true }
                )
            }
        }
        if(details) parts.forEach { part ->
            Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=6.dp)) {
                Text(part.name,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
                if(part.weightG>0) Text("${(part.weightG*factor).roundToInt()} g   "+UnitCalc.formatEnergy(part.calories*factor,useKj),style=MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(tr("确认删除", "Delete Entry")) },
            text = {
                Text(tr("确定要删除 \"${meal.name}\" 吗？", "Delete \"${meal.name}\"?"))
            },
            confirmButton = {
                TextButton(
                    onClick = { onDelete(); showDeleteConfirm = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text(tr("删除", "Delete")) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(tr("取消", "Cancel")) }
            }
        )
    }

    showFullScreenImage?.let { path ->
        FullScreenImageDialog(imagePath = path, onDismiss = { showFullScreenImage = null })
    }
}

@Composable
private fun CompactIconAction(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(15.dp),
            tint = tint
        )
    }
}

@Composable
private fun EnergyPanel(state: HomeUiState, setup: () -> Unit) {
    val hasGoal = state.calorieGoal > 0
    val amount = if (hasGoal) kotlin.math.abs(state.caloriesLeft) else state.caloriesSupplied
    val cream = Color(0xFFEAF6E9)
    Surface(shape = RoundedCornerShape(26.dp), color = Color(0xFF144C40), contentColor = cream) {
        Column(Modifier.fillMaxWidth().padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (!hasGoal) (if (state.isToday) "今日摄入" else "当日摄入")
                    else if (state.caloriesLeft < 0) "已超出"
                    else "剩余热量",
                    Modifier.weight(1f)
                )
                if (!hasGoal) Surface(onClick = setup, shape = RoundedCornerShape(16.dp),
                    color = cream.copy(alpha = .14f), contentColor = cream) {
                    Text("设置目标  ›", Modifier.padding(horizontal = 13.dp, vertical = 7.dp), fontSize = 13.sp)
                }
            }
            Text(UnitCalc.formatEnergy(amount, state.useKj), fontSize = 36.sp, fontWeight = FontWeight.Bold)
            if (hasGoal) Text("已摄入 ${UnitCalc.formatEnergy(state.caloriesSupplied,state.useKj)}   /   目标 ${UnitCalc.formatEnergy(state.calorieGoal,state.useKj)}", fontSize = 13.sp)
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf(Triple("蛋白质", state.proteinTracked, state.proteinGoal),
                    Triple("碳水", state.carbsTracked, state.carbsGoal),
                    Triple("脂肪", state.fatTracked, state.fatGoal)).forEachIndexed { index,(name,now,goal) ->
                    Column(Modifier.weight(1f)) {
                        Text(name, fontSize = 13.sp, color = cream.copy(alpha = .8f))
                        Text("${now.roundToInt()} g", fontWeight = FontWeight.SemiBold)
                        if (goal > 0) LinearProgressIndicator(progress = { (now / goal).toFloat().coerceIn(0f,1f) },
                            color = listOf(Color(0xFFABEDBB),Color(0xFFFFD390),Color(0xFFBBD9FE))[index],
                            trackColor = cream.copy(alpha = .17f), modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                }
            }
        }
    }
}
