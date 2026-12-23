package com.example.nutritracker.feature.meal

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.nutritracker.data.dao.IntakeWithMeal
import com.example.nutritracker.data.dao.RecipeWithIngredients
import com.example.nutritracker.data.entity.Intake
import com.example.nutritracker.data.entity.IntakeType
import com.example.nutritracker.data.entity.Meal
import com.example.nutritracker.feature.camera.AnalysisTask
import com.example.nutritracker.feature.camera.NutritionResult
import com.example.nutritracker.feature.camera.TaskStatus
import com.example.nutritracker.ui.components.*
import com.example.nutritracker.ui.theme.*
import com.example.nutritracker.util.LocalIsChinese
import com.example.nutritracker.util.LocaleHelper
import com.example.nutritracker.util.UnitCalc
import com.example.nutritracker.util.tr
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddMealScreen(
    intakeTypeId: Int,
    dateEpochDay: Long = LocalDate.now().toEpochDay(),
    initialBarcode: String = "",
    initialLabelUri: String = "",
    onNavigateToCamera: (Int, Long) -> Unit,
    onNavigateToCameraMode: (Int, Long, String) -> Unit = { t, d, _ -> onNavigateToCamera(t, d) },
    onMealSaved: () -> Unit,
    onNavigateToEdit: (Long, Long, Int, Long) -> Unit,
    onNavigateToLibrary: (Int, Long) -> Unit,
    navController: NavController,
    vm: AddMealViewModel = hiltViewModel()
) {
    val initialType = remember(intakeTypeId) {
        IntakeType.entries.getOrNull(intakeTypeId) ?: IntakeType.suggestForTime()
    }
    var selectedTypeOrdinal by rememberSaveable(intakeTypeId) {
        mutableStateOf(initialType.ordinal)
    }
    var selectedDateEpochDay by rememberSaveable(dateEpochDay) {
        mutableStateOf(dateEpochDay)
    }
    val intakeType = IntakeType.entries.getOrElse(selectedTypeOrdinal) { initialType }
    val targetDate = remember(selectedDateEpochDay) { LocalDate.ofEpochDay(selectedDateEpochDay) }

    LaunchedEffect(intakeType, targetDate) {
        vm.setTargetContext(intakeType, targetDate)
    }

    val todayIntakes by vm.todayIntakes.collectAsStateWithLifecycle()
    val recentIntakes by vm.recentIntakes.collectAsStateWithLifecycle()
    val librarySearchResults by vm.filteredLibraryMeals.collectAsStateWithLifecycle()
    val foodLibrary by vm.library.collectAsStateWithLifecycle(initialValue = emptyList())
    val recipes by vm.recipes.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val useKj by vm.useKj.collectAsStateWithLifecycle()
    val offResults by vm.offResults.collectAsStateWithLifecycle()
    val offLoading by vm.offLoading.collectAsStateWithLifecycle()
    val offError by vm.offError.collectAsStateWithLifecycle()
    val offSearched by vm.offSearched.collectAsStateWithLifecycle()
    val labelAiLoading by vm.labelAiLoading.collectAsStateWithLifecycle()
    val labelAiError by vm.labelAiError.collectAsStateWithLifecycle()

    val aiTasks by vm.aiTasks.collectAsStateWithLifecycle()
    val aiActiveCount by vm.aiActiveCount.collectAsStateWithLifecycle()
    val pendingConfirmTasks by vm.pendingConfirmTasks.collectAsStateWithLifecycle()
    val failedTasks by vm.failedTasks.collectAsStateWithLifecycle()
    val analysisError by vm.analysisError.collectAsStateWithLifecycle()
    val analysisSuccess by vm.analysisSuccess.collectAsStateWithLifecycle(initialValue = null)

    var showImport by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(true) }
    var showManualAdd by remember { mutableStateOf(false) }
    var showTextAi by remember { mutableStateOf(false) }
    var reviewingTask by remember { mutableStateOf<AnalysisTask?>(null) }
    var quickLogMealTarget by remember { mutableStateOf<Meal?>(null) }
    var quickLogRecipeTarget by remember { mutableStateOf<RecipeWithIngredients?>(null) }
    var showLabelParserDialog by remember { mutableStateOf(false) }
    var labelDialogName by remember { mutableStateOf("") }
    var labelDialogText by remember { mutableStateOf("") }
    var labelDialogFallbackMeal by remember { mutableStateOf<Meal?>(null) }
    var labelDialogIsPerMl by remember { mutableStateOf(false) }
    var consumedInitialBarcode by rememberSaveable(initialBarcode) { mutableStateOf(false) }
    var consumedInitialLabel by rememberSaveable(initialLabelUri) { mutableStateOf(false) }

    val scannedBarcodeState = navController.currentBackStackEntry?.savedStateHandle
        ?.getStateFlow<String?>("scanned_barcode", null)?.collectAsStateWithLifecycle()
    val labelImageUriState = navController.currentBackStackEntry?.savedStateHandle
        ?.getStateFlow<String?>("label_image_uri", null)?.collectAsStateWithLifecycle()

    LaunchedEffect(scannedBarcodeState?.value) {
        val code = scannedBarcodeState?.value
        if (!code.isNullOrBlank()) {
            navController.currentBackStackEntry?.savedStateHandle?.remove<String>("scanned_barcode")
            showImport = false
            vm.setSearchQuery(code)
            vm.searchOpenFoodFacts()
        }
    }

    LaunchedEffect(initialBarcode) {
        if (initialBarcode.isNotBlank() && !consumedInitialBarcode) {
            consumedInitialBarcode = true
            showImport = false
            vm.setSearchQuery(initialBarcode)
            vm.searchOpenFoodFacts()
        }
    }

    val context = LocalContext.current

    fun triggerLabelImageParse(uriStr: String) {
        showImport = false
        showLabelParserDialog = true
        labelDialogFallbackMeal = null
        labelDialogIsPerMl = false
        vm.analyzeNutritionLabelImage(context, Uri.parse(uriStr)) { name, canonicalText, fallbackMeal, isPerMl ->
            if (name.isNotBlank()) labelDialogName = name
            labelDialogText = canonicalText
            labelDialogFallbackMeal = fallbackMeal
            labelDialogIsPerMl = isPerMl
        }
    }

    LaunchedEffect(labelImageUriState?.value) {
        val uriStr = labelImageUriState?.value
        if (!uriStr.isNullOrBlank()) {
            navController.currentBackStackEntry?.savedStateHandle?.remove<String>("label_image_uri")
            triggerLabelImageParse(uriStr)
        }
    }

    LaunchedEffect(initialLabelUri) {
        if (initialLabelUri.isNotBlank() && !consumedInitialLabel) {
            consumedInitialLabel = true
            triggerLabelImageParse(initialLabelUri)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    val firstPendingId = pendingConfirmTasks.firstOrNull()?.id
    LaunchedEffect(firstPendingId) {
        if (firstPendingId != null && reviewingTask == null) {
            reviewingTask = pendingConfirmTasks.firstOrNull()
        }
    }

    val selectedImageUrisStr = navController.currentBackStackEntry?.savedStateHandle
        ?.getStateFlow<String?>("selected_image_uris", null)?.collectAsStateWithLifecycle()
    val selectedImageNotes = navController.currentBackStackEntry?.savedStateHandle
        ?.getStateFlow<String?>("selected_image_notes", null)?.collectAsStateWithLifecycle()
    val returnedDateEpochDay = navController.currentBackStackEntry?.savedStateHandle
        ?.getStateFlow<Long?>("selected_date", null)?.collectAsStateWithLifecycle()
    val returnedIntakeTypeId = navController.currentBackStackEntry?.savedStateHandle
        ?.getStateFlow<Int?>("intake_type_id", null)?.collectAsStateWithLifecycle()

    LaunchedEffect(selectedImageUrisStr?.value) {
        val urisJson = selectedImageUrisStr?.value
        if (!urisJson.isNullOrBlank()) {
            val notes = selectedImageNotes?.value ?: ""
            val camDateEpochDay = returnedDateEpochDay?.value ?: selectedDateEpochDay
            val camType = IntakeType.entries.getOrNull(returnedIntakeTypeId?.value ?: intakeType.ordinal) ?: intakeType
            navController.currentBackStackEntry?.savedStateHandle?.remove<String>("selected_image_uris")
            navController.currentBackStackEntry?.savedStateHandle?.remove<String>("selected_image_notes")
            navController.currentBackStackEntry?.savedStateHandle?.remove<Int>("intake_type_id")
            navController.currentBackStackEntry?.savedStateHandle?.remove<Long>("selected_date")
            try {
                val listType = object : TypeToken<List<String>>() {}.type
                val uriStrings: List<String> = Gson().fromJson(urisJson, listType)
                val uris = uriStrings.map { Uri.parse(it) }
                vm.analyzeAndCreateMeals(context, uris, camType, notes, LocalDate.ofEpochDay(camDateEpochDay))
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(analysisSuccess) {
        analysisSuccess?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }

    LaunchedEffect(analysisError) {
        analysisError?.let { errorMsg ->
            snackbarHostState.showSnackbar(errorMsg)
            vm.clearAnalysisError()
        }
    }

    val reviewing = showImport && vm.draft.isNotEmpty()
    val hasSearchQuery = !showImport && searchQuery.isNotEmpty()
    val handleBack: () -> Unit = {
        when {
            vm.saving -> Unit
            reviewing -> vm.review(emptyList())
            hasSearchQuery -> vm.setSearchQuery("")
            else -> onMealSaved()
        }
    }
    androidx.activity.compose.BackHandler(reviewing || hasSearchQuery || vm.saving) {
        handleBack()
    }
    Scaffold(
        modifier = Modifier.imePadding(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (reviewing) "确认食材 · ${vm.draft.size}" else mealTypeLabel(intakeType),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = LocaleHelper.formatFullDate(targetDate, LocalIsChinese.current),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(enabled = !vm.saving, onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("返回", "Back"))
                    }
                },
                actions = {
                    if (reviewing) TextButton(enabled = !vm.saving, onClick = { vm.review(emptyList()) }) {
                        Text("返回原文")
                    } else TextButton(onClick = { onNavigateToLibrary(intakeType.ordinal, targetDate.toEpochDay()) }) {
                        Icon(Icons.AutoMirrored.Filled.MenuBook, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("食物库", "Library"))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            MealContextSelector(
                selectedType = intakeType,
                selectedDate = targetDate,
                enabled = !vm.saving,
                onSelectType = { selectedTypeOrdinal = it.ordinal },
                onSelectDate = { selectedDateEpochDay = it.toEpochDay() }
            )
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                if (!reviewing) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.ContentPadding, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(selected = showImport, onClick = { showImport = true }, label = { Text("清单导入") })
                        FilterChip(selected = !showImport, onClick = { showImport = false }, label = { Text("常用") })
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { showManualAdd = true }, contentPadding = PaddingValues(4.dp)) { Text("自定义") }
                        IconButton(onClick = { onNavigateToCamera(intakeType.ordinal, targetDate.toEpochDay()) }) { Icon(Icons.Filled.CameraAlt, "拍照") }
                    }
                }
                if (showImport) {
                    IngredientSheet(vm, intakeType, targetDate, ai = { showTextAi = true }, saved = onMealSaved)
                } else {
                // Local food library & recipe search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { vm.setSearchQuery(it) },
                    placeholder = {
                        Text(
                            text = tr("搜索食物/食谱...", "Search foods or recipes..."),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { vm.setSearchQuery("") }) {
                                    Icon(Icons.Filled.Clear, tr("清除", "Clear"))
                                }
                            }
                            IconButton(onClick = {
                                onNavigateToCameraMode(intakeType.ordinal, targetDate.toEpochDay(), "barcode")
                            }) {
                                Icon(Icons.Filled.QrCodeScanner, tr("扫条码", "Scan barcode"))
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.ContentPadding, vertical = 4.dp)
                )

                // Search results or recent/recipes
                if (searchQuery.isNotBlank()) {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(start = Dimens.ContentPadding, end = Dimens.ContentPadding, top = Dimens.ContentPadding, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (recipes.isNotEmpty()) {
                            item {
                                Text(tr("匹配食谱", "Matching Recipes"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            items(recipes, key = { "rec_${it.recipe.id}" }) { r ->
                                RecipeQuickCard(r, useKj) { quickLogRecipeTarget = r }
                            }
                        }
                        if (librarySearchResults.isNotEmpty()) {
                            item {
                                Text(tr("食物库结果", "Food Library"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            items(librarySearchResults, key = { "lib_${it.id}_${it.name}" }) { m ->
                                LibraryQuickCard(m, useKj) { quickLogMealTarget = m }
                            }
                        }
                        if (recipes.isEmpty() && librarySearchResults.isEmpty() && !offSearched) {
                            item {
                                Text(
                                    text = tr(
                                        "本地未找到？试试在线搜索包装食品或自定义。",
                                        "No local matches — try Open Food Facts or Manual entry."
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                                )
                            }
                        }
                        item(key = "off_action") {
                            OutlinedButton(
                                onClick = { vm.searchOpenFoodFacts() },
                                enabled = !offLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                if (offLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(tr("正在搜索 Open Food Facts...", "Searching Open Food Facts..."))
                                } else {
                                    Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        if (offSearched && offError == null) {
                                            tr("重新搜索 Open Food Facts", "Search Open Food Facts again")
                                        } else {
                                            tr("在线搜索 Open Food Facts", "Search Open Food Facts")
                                        }
                                    )
                                }
                            }
                        }
                        if (offError != null) {
                            item(key = "off_error") {
                                Text(
                                    text = tr("在线搜索失败：${offError}", "Online search failed: ${offError}"),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (offResults.isNotEmpty()) {
                            item(key = "off_header") {
                                Text(
                                    tr("Open Food Facts 在线结果", "Open Food Facts"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            itemsIndexed(
                                offResults,
                                key = { index, m -> "off_${index}_${m.name}" }
                            ) { _, m ->
                                LibraryQuickCard(m, useKj) { quickLogMealTarget = m }
                            }
                        } else if (offSearched && !offLoading && offError == null) {
                            item(key = "off_empty") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = tr("未找到匹配商品，可直接录入包装营养成分表并关联。", "Not found — paste the nutrition label to save it."),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = {
                                            val bHint = searchQuery.trim().takeIf { it.all { c -> c.isDigit() } && it.length in 8..14 }
                                            labelDialogName = if (bHint == null) searchQuery.trim() else ""
                                            labelDialogText = ""
                                            labelDialogFallbackMeal = null
                                            labelDialogIsPerMl = false
                                            vm.clearLabelAiError()
                                            showLabelParserDialog = true
                                        }) {
                                            Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(tr("粘贴营养表", "Paste Label"))
                                        }
                                        TextButton(onClick = {
                                            onNavigateToCameraMode(intakeType.ordinal, targetDate.toEpochDay(), "label")
                                        }) {
                                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(tr("拍营养表建档", "Scan Label"))
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (recentIntakes.isNotEmpty()) {
                        RecentIntakesRow(
                            intakes = recentIntakes,
                            targetDate = targetDate,
                            useKj = useKj,
                            onSelect = { item ->
                                vm.quickAddIntake(item.meal, item.amount, intakeType, targetDate, item.unit)
                            }
                        )
                    }

                    if (recipes.isNotEmpty()) {
                        RecipeChipsRow(
                            recipes = recipes,
                            onSelect = { quickLogRecipeTarget = it }
                        )
                    }

                    if (todayIntakes.isEmpty()) {
                        EmptyMealState(intakeType = intakeType)
                    } else {
                        val totalKcal = todayIntakes.sumOf { it.meal.energyKcal100 * it.intake.amount / 100.0 }
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = Dimens.ContentPadding, vertical = 8.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tr("本餐总计", "Meal Total"),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = UnitCalc.formatEnergy(totalKcal, useKj),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = Dimens.ContentPadding, end = Dimens.ContentPadding, top = 4.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(todayIntakes, key = { it.intake.id }) { item ->
                                Box(modifier = Modifier.animateItem()) {
                                    MealIntakeCard(
                                        item = item,
                                        useKj = useKj,
                                        onEdit = { onNavigateToEdit(item.intake.id, item.meal.id, intakeType.ordinal, targetDate.toEpochDay()) },
                                        onDelete = { vm.deleteIntake(item.intake) }
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }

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
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showManualAdd) {
        ManualAddDialog(
            useKj = useKj,
            onDismiss = { showManualAdd = false },
            onConfirm = { mode, name, kcal, carbs, fat, protein, weight, portionLabel, fiber, sugars, satFat, sodium, cholesterol ->
                vm.createManualMeal(
                    mode = mode,
                    name = name,
                    kcalInput = kcal,
                    carbsInput = carbs,
                    fatInput = fat,
                    proteinInput = protein,
                    weightGrams = weight,
                    portionLabel = portionLabel,
                    fiberInput = fiber,
                    sugarsInput = sugars,
                    satFatInput = satFat,
                    sodiumInput = sodium,
                    cholesterolInput = cholesterol,
                    intakeType = intakeType,
                    date = targetDate
                )
                showManualAdd = false
            }
        )
    }

    if (showTextAi) {
        QuickAiTextLogDialog(
            initialType = intakeType,
            initialText = vm.importText,
            onDismiss = { showTextAi = false },
            onSubmit = { desc, chosenType ->
                vm.analyzeTextMeal(desc, chosenType, targetDate)
                showTextAi = false
            }
        )
    }

    reviewingTask?.let { task ->
        AiResultReviewDialog(
            task = task,
            useKj = useKj,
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

    if (showLabelParserDialog) {
        val barcodeHint = searchQuery.trim().takeIf { it.all { c -> c.isDigit() } && it.length in 8..14 }
        var saving by remember { mutableStateOf(false) }
        val textParsed = remember(labelDialogText, labelDialogName) { NutritionLabelParser.parse(labelDialogText, labelDialogName) }
        val parsed = textParsed ?: labelDialogFallbackMeal?.copy(
            name = labelDialogName.trim().ifEmpty { labelDialogFallbackMeal?.name.orEmpty().ifEmpty { "包装食品" } }
        )
        AlertDialog(
            onDismissRequest = { if (!saving && !labelAiLoading) showLabelParserDialog = false },
            title = { Text(tr("包装营养成分表解析", "Parse Nutrition Label")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (barcodeHint != null) {
                            Text(
                                tr("将绑定条码：$barcodeHint", "Will bind barcode: $barcodeHint"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        TextButton(
                            enabled = !saving && !labelAiLoading,
                            onClick = {
                                onNavigateToCameraMode(intakeType.ordinal, targetDate.toEpochDay(), "label")
                            }
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(tr("拍照识别营养表", "Scan Label"))
                        }
                    }
                    if (labelAiLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            tr("正在识别营养成分表...", "Recognizing nutrition label..."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    labelAiError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedTextField(
                        value = labelDialogName,
                        onValueChange = { labelDialogName = it },
                        label = { Text(tr("商品名称", "Product Name")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = labelDialogText,
                        onValueChange = {
                            labelDialogText = it
                            labelDialogFallbackMeal = null
                            labelDialogIsPerMl = false
                        },
                        label = { Text(tr("粘贴营养表（默认每100g，每份请注明克数）", "Paste label (default 100g, specify serving grams)")) },
                        placeholder = { Text("能量 223千焦\n蛋白质 5.0克\n脂肪 2.5克\n碳水化合物 2.8克\n钠 25毫克") },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (parsed != null) {
                        val basisLabel = if (labelDialogIsPerMl) tr("每100ml", "Per 100ml") else tr("每100g", "Per 100g")
                        Text(
                            tr(
                                "$basisLabel：${UnitCalc.formatEnergy(parsed.energyKcal100, useKj)} · 蛋 ${parsed.proteins100}g · 脂 ${parsed.fat100}g · 碳 ${parsed.carbohydrates100}g" +
                                    (parsed.sodium100?.let { " · 钠 ${it.roundToInt()}mg" } ?: ""),
                                "$basisLabel: ${UnitCalc.formatEnergy(parsed.energyKcal100, useKj)} · P ${parsed.proteins100}g · F ${parsed.fat100}g · C ${parsed.carbohydrates100}g"
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (labelDialogIsPerMl) {
                            Text(
                                tr("注：原表按毫升标注，当前按 100ml 数值暂存", "Note: Label is per ml; stored as per 100ml"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (labelDialogText.isNotBlank() && !labelAiLoading) {
                        Text(tr("请检查营养数据和计量单位，每份需注明克数，且只保留一列。",
                            "Check the label. Use one column and specify grams per serving."),
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = parsed != null && !saving && !labelAiLoading,
                    onClick = {
                        parsed?.let { meal ->
                            if (saving) return@let
                            saving = true
                            vm.saveLabelFood(meal, barcodeHint) { stored, bound ->
                                saving = false
                                if (stored != null) {
                                    quickLogMealTarget = stored
                                    showLabelParserDialog = false
                                }
                                if (!bound) {
                                    val isZh = LocaleHelper.isChinese(context)
                                    Toast.makeText(
                                        context,
                                        if (stored == null) LocaleHelper.tr(isZh, "保存失败，请重试", "Save failed. Try again.")
                                        else LocaleHelper.tr(isZh, "食物已保存，条码绑定失败", "Saved without barcode"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    }
                ) { Text(tr("保存并记录", "Save & Log")) }
            },
            dismissButton = {
                TextButton(enabled = !saving && !labelAiLoading, onClick = { showLabelParserDialog = false }) { Text(tr("取消", "Cancel")) }
            }
        )
    }

    quickLogMealTarget?.let { meal ->
        PortionLogDialog(
            meal = meal,
            useKj = useKj,
            onDismiss = { quickLogMealTarget = null },
            onConfirm = { grams ->
                vm.quickAddIntake(meal, grams, intakeType, targetDate)
                quickLogMealTarget = null
                vm.setSearchQuery("")
            }
        )
    }

    quickLogRecipeTarget?.let { r ->
        RecipeLogDialog(
            recipe = r,
            useKj = useKj,
            onDismiss = { quickLogRecipeTarget = null },
            onConfirm = { servings ->
                vm.logRecipe(r, servings, intakeType, targetDate)
                quickLogRecipeTarget = null
                vm.setSearchQuery("")
            }
        )
    }
}

@Composable
private fun MealContextSelector(
    selectedType: IntakeType,
    selectedDate: LocalDate,
    enabled: Boolean,
    onSelectType: (IntakeType) -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    val isZh = LocalIsChinese.current
    var showDatePicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.ContentPadding, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = { onSelectDate(selectedDate.minusDays(1)) },
                enabled = enabled,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Filled.ChevronLeft,
                    contentDescription = tr("前一天", "Previous day"),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                onClick = { if (enabled) showDatePicker = true },
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    Icon(
                        Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = LocaleHelper.formatDateWithWeekday(selectedDate, isZh),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            IconButton(
                onClick = { onSelectDate(selectedDate.plusDays(1)) },
                enabled = enabled,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = tr("后一天", "Next day"),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IntakeType.entries.forEach { type ->
                FilterChip(
                    selected = type == selectedType,
                    enabled = enabled,
                    onClick = { onSelectType(type) },
                    label = { Text(mealTypeLabel(type), maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            mealTypeIcon(type),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = selectedDate,
            onDismiss = { showDatePicker = false },
            onConfirm = {
                onSelectDate(it)
                showDatePicker = false
            }
        )
    }
}

@Composable
private fun EmptyMealState(intakeType: IntakeType) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                mealTypeIcon(intakeType),
                contentDescription = null,
                modifier = Modifier
                    .size(64.dp)
                    .graphicsLayer { scaleX = pulseScale; scaleY = pulseScale },
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
            Text(tr("还没有记录", "No entries yet"), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                tr(
                    "从上方搜索，或添加自定义食物",
                    "Tap Photo, AI Text, or search your library above"
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun MealIntakeCard(
    item: IntakeWithMeal,
    useKj: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val intake = item.intake
    val meal = item.meal
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var showFullScreenImage by remember { mutableStateOf<String?>(null) }

    val foodItems = remember(meal.foodItemsJson) { meal.parts() }
    val factor = meal.ingredientScale(intake.amount, foodItems)

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier
                .clickable { expanded = !expanded }
                .animateContentSize(
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val thumbnailPath = meal.localImagePath
                if (thumbnailPath != null && File(thumbnailPath).exists()) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(File(thumbnailPath))
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { showFullScreenImage = thumbnailPath },
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(MaterialTheme.shapes.medium),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Restaurant, null, modifier = Modifier.size(28.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = meal.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (foodItems.isNotEmpty()) {
                            Icon(
                                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = tr("展开", "Expand"),
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = if (foodItems.isNotEmpty()) {
                            "${foodItems.size} 种食材 · ${(factor * 100).roundToInt()}%"
                        } else {
                            meal.formatIntakeAmount(intake.amount, intake.unit)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!expanded) {
                        val factor = intake.amount / 100.0
                        Text(
                            text = tr(
                                "碳水 ${(meal.carbohydrates100 * factor).roundToInt()}g · 脂肪 ${(meal.fat100 * factor).roundToInt()}g · 蛋白质 ${(meal.proteins100 * factor).roundToInt()}g",
                                "C ${(meal.carbohydrates100 * factor).roundToInt()}g · F ${(meal.fat100 * factor).roundToInt()}g · P ${(meal.proteins100 * factor).roundToInt()}g"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }

                val kcal = meal.energyKcal100 * intake.amount / 100.0
                Text(
                    text = UnitCalc.formatEnergy(kcal, useKj),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )

                IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Edit, contentDescription = tr("编辑", "Edit"), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { showDeleteConfirm = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Delete, contentDescription = tr("删除", "Delete"), modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                }
            }

            if (expanded && foodItems.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                Column(modifier = Modifier.padding(12.dp)) {
                    foodItems.forEach { sub ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Fastfood, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))
                            Text(sub.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            if (sub.weightG > 0.0) {
                                Text("${(sub.weightG * factor).roundToInt()}g", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(UnitCalc.formatEnergy(sub.calories * factor, useKj), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(tr("确认删除", "Delete Entry")) },
            text = { Text(tr("确定要删除这条记录吗？", "Delete this entry?")) },
            confirmButton = {
                TextButton(
                    onClick = { onDelete(); showDeleteConfirm = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text(tr("删除", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text(tr("取消", "Cancel")) } }
        )
    }

    showFullScreenImage?.let { path ->
        FullScreenImageDialog(imagePath = path, onDismiss = { showFullScreenImage = null })
    }
}

@Composable
private fun ManualAddDialog(
    useKj: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        mode: ManualEntryMode,
        name: String,
        kcal: Double,
        carbs: Double,
        fat: Double,
        protein: Double,
        weight: Double,
        portionLabel: String?,
        fiber: Double?,
        sugars: Double?,
        satFat: Double?,
        sodium: Double?,
        cholesterol: Double?
    ) -> Unit
) {
    var mode by remember { mutableStateOf(ManualEntryMode.WHOLE_PORTION) }
    var name by remember { mutableStateOf("") }
    var energy by remember { mutableStateOf("") }
    var carbs by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("100") }
    val defaultPortionLabel = tr("份", "serving")
    var portionLabel by remember { mutableStateOf(defaultPortionLabel) }
    var showMicros by remember { mutableStateOf(false) }
    var fiber by remember { mutableStateOf("") }
    var sugars by remember { mutableStateOf("") }
    var satFat by remember { mutableStateOf("") }
    var sodium by remember { mutableStateOf("") }
    var cholesterol by remember { mutableStateOf("") }

    val isZh = LocalIsChinese.current
    val energyVal = energy.toDoubleOrNull()
    val weightVal = weight.toDoubleOrNull()
    val isValid = name.isNotBlank() &&
        energyVal != null && energyVal >= 0.0 &&
        (mode == ManualEntryMode.QUICK_ADD || (weightVal != null && weightVal > 0.0))

    val unitLabel = UnitCalc.energyUnitLabel(useKj)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("自定义食物", "Manual / Quick Add"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    ManualEntryMode.entries.forEachIndexed { idx, m ->
                        SegmentedButton(
                            selected = mode == m,
                            onClick = { mode = m },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = ManualEntryMode.entries.size)
                        ) {
                            Text(m.displayLabel(isZh), style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        }
                    }
                }

                Text(
                    text = when (mode) {
                        ManualEntryMode.PER_100G -> tr("输入每 100g 包装营养表及食用克重", "Enter label nutrition per 100g and serving weight")
                        ManualEntryMode.WHOLE_PORTION -> tr("直接输入整份食物总重及总热量，系统自动换算", "Enter total serving weight & calories — auto-scaled")
                        ManualEntryMode.QUICK_ADD -> tr("只填名称与总热量即可极速记录（宏量可选）", "Name and calories only for instant logging")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(tr("食物名称", "Food name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = energy,
                    onValueChange = { energy = it },
                    label = {
                        Text(
                            if (mode == ManualEntryMode.PER_100G) tr("每100g热量 ($unitLabel)", "Calories / 100g ($unitLabel)")
                            else tr("总热量 ($unitLabel)", "Total calories ($unitLabel)")
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )

                if (mode != ManualEntryMode.QUICK_ADD) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = weight,
                            onValueChange = { weight = it },
                            label = { Text(tr("份量 (g)", "Weight (g)")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                        if (mode == ManualEntryMode.WHOLE_PORTION) {
                            OutlinedTextField(
                                value = portionLabel,
                                onValueChange = { portionLabel = it },
                                label = { Text(tr("单位(碗/个/份)", "Unit (bowl/pc)")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = carbs,
                        onValueChange = { carbs = it },
                        label = { Text(tr("碳水(g)", "Carbs (g)")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = fat,
                        onValueChange = { fat = it },
                        label = { Text(tr("脂肪(g)", "Fat (g)")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = protein,
                        onValueChange = { protein = it },
                        label = { Text(tr("蛋白(g)", "Protein (g)")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                }

                if (mode != ManualEntryMode.QUICK_ADD) {
                    TextButton(
                        onClick = { showMicros = !showMicros },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            if (showMicros) tr("收起微量营养素", "Hide micronutrients")
                            else tr("展开微量营养素（纤维/糖/钠等，可选）", "Show micronutrients (fiber, sugars, sodium, optional)")
                        )
                    }
                    if (showMicros) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = fiber, onValueChange = { fiber = it },
                                label = { Text(tr("纤维(g)", "Fiber (g)")) }, singleLine = true, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                            OutlinedTextField(
                                value = sugars, onValueChange = { sugars = it },
                                label = { Text(tr("糖(g)", "Sugars (g)")) }, singleLine = true, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = satFat, onValueChange = { satFat = it },
                                label = { Text(tr("饱和脂肪(g)", "Sat. Fat (g)")) }, singleLine = true, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                            OutlinedTextField(
                                value = sodium, onValueChange = { sodium = it },
                                label = { Text(tr("钠(mg)", "Sodium (mg)")) }, singleLine = true, modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                            )
                        }
                        OutlinedTextField(
                            value = cholesterol, onValueChange = { cholesterol = it },
                            label = { Text(tr("胆固醇(mg)", "Cholesterol (mg)")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val kcal = UnitCalc.displayEnergyToKcal(energyVal ?: 0.0, useKj)
                    onConfirm(
                        mode,
                        name,
                        kcal,
                        (carbs.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                        (fat.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                        (protein.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                        weightVal ?: 100.0,
                        portionLabel,
                        fiber.toDoubleOrNull()?.coerceAtLeast(0.0),
                        sugars.toDoubleOrNull()?.coerceAtLeast(0.0),
                        satFat.toDoubleOrNull()?.coerceAtLeast(0.0),
                        sodium.toDoubleOrNull()?.coerceAtLeast(0.0),
                        cholesterol.toDoubleOrNull()?.coerceAtLeast(0.0)
                    )
                },
                enabled = isValid
            ) { Text(tr("添加", "Add")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}

@Composable
private fun RecentIntakesRow(
    intakes: List<AddMealViewModel.RecentIntake>,
    targetDate: LocalDate,
    useKj: Boolean,
    onSelect: (AddMealViewModel.RecentIntake) -> Unit
) {
    var confirmItem by remember { mutableStateOf<AddMealViewModel.RecentIntake?>(null) }

    val isZh = LocalIsChinese.current
    Column {
        Text(
            text = tr("近期常吃", "Recently Eaten"),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.ContentPadding, vertical = 4.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = Dimens.ContentPadding)
        ) {
            items(intakes.size, key = { "recent_${intakes[it].meal.id}" }) { index ->
                val item = intakes[index]
                SuggestionChip(
                    onClick = { confirmItem = item },
                    label = {
                        Text(
                            "${item.meal.name} · ${item.meal.formatIntakeAmount(item.amount, item.unit)} · ${UnitCalc.formatEnergy(item.kcal, useKj)}",
                            maxLines = 1,
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    icon = {
                        Icon(Icons.Filled.Restore, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                )
            }
        }
    }

    confirmItem?.let { item ->
        val dateStr = LocaleHelper.formatMonthDay(targetDate, isZh)
        AlertDialog(
            onDismissRequest = { confirmItem = null },
            title = { Text(tr("复用记录", "Re-log Meal")) },
            text = {
                Text(
                    tr(
                        "将 \"${item.meal.name}\"\n${item.meal.formatIntakeAmount(item.amount, item.unit)} · ${UnitCalc.formatEnergy(item.kcal, useKj)}\n添加到 $dateStr 的饮食？",
                        "Add \"${item.meal.name}\"\n${item.meal.formatIntakeAmount(item.amount, item.unit)} · ${UnitCalc.formatEnergy(item.kcal, useKj)}\nto $dateStr?"
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { onSelect(item); confirmItem = null }) { Text(tr("确认添加", "Add")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmItem = null }) { Text(tr("取消", "Cancel")) }
            }
        )
    }
}

@Composable
private fun RecipeChipsRow(
    recipes: List<RecipeWithIngredients>,
    onSelect: (RecipeWithIngredients) -> Unit
) {
    Column {
        Text(
            text = tr("我的食谱 / 套餐", "My Recipes / Presets"),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Dimens.ContentPadding, vertical = 4.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = Dimens.ContentPadding)
        ) {
            items(recipes.size, key = { "rec_chip_${recipes[it].recipe.id}" }) { idx ->
                val r = recipes[idx]
                AssistChip(
                    onClick = { onSelect(r) },
                    label = { Text(r.recipe.name) },
                    leadingIcon = { Icon(Icons.Filled.RestaurantMenu, null, Modifier.size(16.dp)) }
                )
            }
        }
    }
}

@Composable
private fun LibraryQuickCard(meal: Meal, useKj: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        ListItem(
            headlineContent = { Text(meal.name, fontWeight = FontWeight.Medium) },
            supportingContent = {
                Text(
                    tr(
                        "每100g: ${UnitCalc.formatEnergy(meal.energyKcal100, useKj)} · 碳水 ${meal.carbohydrates100.roundToInt()}g · 脂肪 ${meal.fat100.roundToInt()}g · 蛋白 ${meal.proteins100.roundToInt()}g",
                        "Per 100g: ${UnitCalc.formatEnergy(meal.energyKcal100, useKj)} · C ${meal.carbohydrates100.roundToInt()}g · F ${meal.fat100.roundToInt()}g · P ${meal.proteins100.roundToInt()}g"
                    )
                )
            },
            trailingContent = {
                Icon(Icons.Filled.AddCircleOutline, contentDescription = tr("添加", "Add"), tint = MaterialTheme.colorScheme.primary)
            },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        )
    }
}

@Composable
private fun RecipeQuickCard(recipe: RecipeWithIngredients, useKj: Boolean, onClick: () -> Unit) {
    val totalKcal = recipe.ingredients.sumOf { it.meal.energyKcal100 * it.ingredient.amountGrams / 100.0 }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
    ) {
        ListItem(
            leadingContent = { Icon(Icons.Filled.RestaurantMenu, null, tint = MaterialTheme.colorScheme.primary) },
            headlineContent = { Text(recipe.recipe.name, fontWeight = FontWeight.SemiBold) },
            supportingContent = {
                Text(
                    tr(
                        "${recipe.ingredients.size} 种食材 · 约 ${UnitCalc.formatEnergy(totalKcal, useKj)}",
                        "${recipe.ingredients.size} items · ~${UnitCalc.formatEnergy(totalKcal, useKj)}"
                    )
                )
            },
            trailingContent = { Icon(Icons.Filled.AddCircle, null, tint = MaterialTheme.colorScheme.primary) },
            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortionLogDialog(
    meal: Meal,
    useKj: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    val isVirtualWholePortion = meal.isVirtualWholePortion()
    var gramsStr by remember { mutableStateOf((meal.portionGrams ?: 100.0).roundToInt().toString()) }
    val grams = gramsStr.toDoubleOrNull() ?: 0.0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("记录 ${meal.name}", "Log ${meal.name}")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (meal.portionGrams != null && !meal.portionLabel.isNullOrBlank()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(0.5, 1.0, 2.0).forEach { mult ->
                            val g = (meal.portionGrams * mult).roundToInt()
                            SuggestionChip(
                                onClick = { gramsStr = g.toString() },
                                label = {
                                    Text(
                                        text = if (isVirtualWholePortion) "${(mult * 100).roundToInt()}%"
                                        else "${mult} ${meal.portionLabel} (${g}g)",
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = gramsStr,
                    onValueChange = { gramsStr = it },
                    label = {
                        Text(
                            if (isVirtualWholePortion) tr("食用比例 (%)", "Portion (%)")
                            else tr("食用克重 (g)", "Serving weight (g)")
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = tr(
                        "预计摄入：${UnitCalc.formatEnergy(meal.energyKcal100 * grams / 100.0, useKj)}",
                        "Estimated: ${UnitCalc.formatEnergy(meal.energyKcal100 * grams / 100.0, useKj)}"
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(grams) }, enabled = grams > 0.0) { Text(tr("添加", "Add")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecipeLogDialog(
    recipe: RecipeWithIngredients,
    useKj: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    var servingsStr by remember { mutableStateOf(recipe.recipe.defaultServings.toString()) }
    val servings = servingsStr.toDoubleOrNull() ?: 0.0
    val baseKcal = recipe.ingredients.sumOf { it.meal.energyKcal100 * it.ingredient.amountGrams / 100.0 }
    val factor = if (recipe.recipe.defaultServings > 0) servings / recipe.recipe.defaultServings else servings

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("记入食谱：${recipe.recipe.name}", "Log Recipe: ${recipe.recipe.name}")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(0.5, 1.0, 1.5, 2.0).forEach { s ->
                        FilterChip(
                            selected = servings == s,
                            onClick = { servingsStr = s.toString() },
                            label = {
                                Text(
                                    text = tr("${s}份", "${s}x"),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = servingsStr,
                    onValueChange = { servingsStr = it },
                    label = { Text(tr("食用份数", "Servings")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = tr(
                        "预计摄入：${UnitCalc.formatEnergy(baseKcal * factor, useKj)}",
                        "Estimated: ${UnitCalc.formatEnergy(baseKcal * factor, useKj)}"
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(servings) }, enabled = servings > 0.0) { Text(tr("确认记入", "Log Recipe")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } }
    )
}
