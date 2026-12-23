package com.example.nutritracker.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.nutritracker.R
import com.example.nutritracker.data.entity.AppLanguage
import com.example.nutritracker.data.entity.ThemeMode
import com.example.nutritracker.ui.theme.Dimens
import com.example.nutritracker.ui.theme.LocalUseDarkTheme
import com.example.nutritracker.ui.theme.SuccessColor
import com.example.nutritracker.ui.theme.SuccessColorDark
import com.example.nutritracker.util.LocalIsChinese
import com.example.nutritracker.util.LocaleHelper
import com.example.nutritracker.util.tr
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateToSources: () -> Unit,
    vm: SettingsViewModel = hiltViewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val exportStatus by vm.exportStatus.collectAsStateWithLifecycle()
    val importStatus by vm.importStatus.collectAsStateWithLifecycle()
    val autoBackupRunning by vm.autoBackupRunning.collectAsStateWithLifecycle()
    val orphanPhotoState by vm.orphanPhotoState.collectAsStateWithLifecycle()
    val isDark = LocalUseDarkTheme.current
    val successColor = if (isDark) SuccessColorDark else SuccessColor
    val context = LocalContext.current

    var showMacroDialog by remember { mutableStateOf(false) }
    var showAiDialog by remember { mutableStateOf(false) }
    var showWaterQuickDialog by remember { mutableStateOf(false) }
    var editingReminderSlot by remember { mutableStateOf<Int?>(null) }

    // Draft buffers decoupled from DataStore flows so users can clear & retype cleanly
    var dayBoundaryDraft by remember(state.dayBoundaryMinutes) { mutableStateOf(state.dayBoundaryMinutes.toString()) }
    var kcalAdjDraft by remember(state.kcalAdjustment) { mutableStateOf(state.kcalAdjustment.toInt().toString()) }
    var waterGoalDraft by remember(state.waterGoalMl) { mutableStateOf(state.waterGoalMl.toString()) }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(
                context,
                LocaleHelper.tr(context, "未授予通知权限，提醒将无法弹出", "Notification permission denied — reminders will not show"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun ensureNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? -> uri?.let { vm.exportData(it) } }

    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> uri?.let { pendingImportUri = it } }

    val autoBackupDirLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        uri?.let { vm.setAutoBackupTreeUri(it) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Dimens.ContentPadding),
        verticalArrangement = Arrangement.spacedBy(Dimens.CardSpacing)
    ) {
        val isZh = LocalIsChinese.current
        Text(
            text = tr("设置", "Settings"),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(vertical = Dimens.ContentPadding)
        )

        // ── 外观与单位 ────────────────────────────────────────────────────
        SectionTitle(icon = Icons.Filled.Palette, title = tr("外观与单位", "Appearance & Units"))

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            Column(modifier = Modifier.padding(Dimens.CardInnerPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("应用语言", "Language"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val langs = AppLanguage.entries
                    langs.forEachIndexed { index, lang ->
                        SegmentedButton(
                            selected = state.appLanguage == lang,
                            onClick = { vm.setAppLanguage(lang) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = langs.size)
                        ) {
                            Text(
                                text = LocaleHelper.appLanguageLabel(lang, isZh),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                HorizontalDivider()
                Text(tr("主题模式", "Theme"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = listOf(
                        ThemeMode.SYSTEM to tr("跟随系统", "System"),
                        ThemeMode.LIGHT to tr("浅色", "Light"),
                        ThemeMode.DARK to tr("深色", "Dark")
                    )
                    modes.forEachIndexed { index, (mode, label) ->
                        SegmentedButton(
                            selected = state.themeMode == mode,
                            onClick = { vm.setThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size)
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("Material You 动态取色", "Dynamic Color"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(tr("根据系统壁纸自动配色", "Match device wallpaper palette"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = state.dynamicColorEnabled, onCheckedChange = { vm.setDynamicColorEnabled(it) })
                    }
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("能量单位", "Energy Unit"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            if (state.useKj) tr("当前：千焦 (kJ)", "Current: Kilojoules (kJ)")
                            else tr("当前：千卡 (kcal)", "Current: Kilocalories (kcal)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SingleChoiceSegmentedButtonRow {
                        SegmentedButton(
                            selected = !state.useKj,
                            onClick = { vm.setUseKj(false) },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) { Text("kcal") }
                        SegmentedButton(
                            selected = state.useKj,
                            onClick = { vm.setUseKj(true) },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) { Text("kJ") }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("身体测量单位", "Measurement Units"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            if (state.usesImperialUnits) tr("当前：英制 (lbs / in)", "Current: Imperial (lbs / in)")
                            else tr("当前：公制 (kg / cm)", "Current: Metric (kg / cm)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SingleChoiceSegmentedButtonRow {
                        SegmentedButton(
                            selected = !state.usesImperialUnits,
                            onClick = { vm.setUsesImperialUnits(false) },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) { Text(tr("公制", "Metric"), maxLines = 1, softWrap = false) }
                        SegmentedButton(
                            selected = state.usesImperialUnits,
                            onClick = { vm.setUsesImperialUnits(true) },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) { Text(tr("英制", "Imperial"), maxLines = 1, softWrap = false) }
                    }
                }
            }
        }

        // ── 计算参数 ──────────────────────────────────────────────────────
        SectionTitle(icon = Icons.Filled.Calculate, title = tr("计算与目标", "Calculations & Goals"))

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            Column(modifier = Modifier.padding(Dimens.CardInnerPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("日边界偏移 (0 ~ 1439 分钟)", "Day Boundary Offset (0–1439 min)"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                Text(
                    tr("例如设为 270 (04:30)，凌晨 4:30 前的记录归入前一天", "e.g., 270 (04:30) counts logs before 4:30 AM toward yesterday"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val bndVal = dayBoundaryDraft.toIntOrNull()
                val bndValid = bndVal != null && bndVal in 0..1439
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = dayBoundaryDraft,
                        onValueChange = { dayBoundaryDraft = it },
                        label = { Text(tr("分钟", "Minutes")) },
                        isError = dayBoundaryDraft.isNotBlank() && !bndValid,
                        modifier = Modifier.width(120.dp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    val safeMin = (bndVal ?: 0).coerceIn(0, 1439)
                    Text(
                        text = "(${safeMin / 60}:${String.format(Locale.US, "%02d", safeMin % 60)})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = { bndVal?.let { vm.updateDayBoundary(it) } },
                        enabled = bndValid && bndVal != state.dayBoundaryMinutes
                    ) { Text(tr("应用", "Apply")) }
                }
            }
        }

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            Column(modifier = Modifier.padding(Dimens.CardInnerPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("每日热量微调 (kcal)", "Daily Calorie Offset (kcal)"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                Text(
                    tr("在 TDEE 基础目标上手动加减 (-3000 ~ +3000 kcal)", "Adjust daily target relative to TDEE (-3000 to +3000 kcal)"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val adjVal = kcalAdjDraft.toDoubleOrNull()
                val adjValid = adjVal != null && adjVal in -3000.0..3000.0
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = kcalAdjDraft,
                        onValueChange = { kcalAdjDraft = it },
                        label = { Text(tr("偏移 kcal", "Offset kcal")) },
                        isError = kcalAdjDraft.isNotBlank() && !adjValid,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                    )
                    FilledTonalIconButton(onClick = {
                        val cur = kcalAdjDraft.toIntOrNull() ?: 0
                        kcalAdjDraft = (-cur).toString()
                    }) {
                        Icon(Icons.Filled.Exposure, contentDescription = tr("正负切换", "Toggle sign"))
                    }
                    FilledTonalButton(
                        onClick = { adjVal?.let { vm.updateKcalAdj(it) } },
                        enabled = adjValid && adjVal != state.kcalAdjustment
                    ) { Text(tr("应用", "Apply")) }
                }
            }
        }

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            ListItem(
                headlineContent = { Text(tr("宏量营养素分配", "Macro Split"), fontWeight = FontWeight.Medium) },
                supportingContent = {
                    Text(
                        tr(
                            "碳水 ${(state.carbPct * 100).roundToInt()}% / 脂肪 ${(state.fatPct * 100).roundToInt()}% / 蛋白质 ${(state.proteinPct * 100).roundToInt()}%",
                            "Carbs ${(state.carbPct * 100).roundToInt()}% / Fat ${(state.fatPct * 100).roundToInt()}% / Protein ${(state.proteinPct * 100).roundToInt()}%"
                        )
                    )
                },
                trailingContent = { TextButton(onClick = { showMacroDialog = true }) { Text(tr("修改", "Edit")) } },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            )
        }

        // 饮水设置
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            Column(modifier = Modifier.padding(Dimens.CardInnerPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("饮水目标与快捷杯量", "Hydration Goal & Quick Amounts"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                    AssistChip(
                        onClick = { if (!state.waterGoalAuto) vm.resetWaterGoalToAuto() },
                        label = {
                            Text(
                                if (state.waterGoalAuto) tr("自动推荐", "Auto") else tr("自定义 · 恢复推荐", "Custom · Reset"),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
                Text(
                    text = tr(
                        "按体重、性别和年龄推荐：${state.waterGoalRecommendedMl} ml（参照《中国居民膳食指南》30–35 ml/kg，不含运动波动）",
                        "Recommended from weight, sex & age: ${state.waterGoalRecommendedMl} ml (30–35 ml/kg baseline)"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val wgVal = waterGoalDraft.toIntOrNull()
                val wgValid = wgVal != null && wgVal in 100..20000
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = waterGoalDraft,
                        onValueChange = { waterGoalDraft = it },
                        label = { Text(tr("每日目标 (ml)", "Daily goal (ml)")) },
                        isError = waterGoalDraft.isNotBlank() && !wgValid,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    FilledTonalButton(
                        onClick = { wgVal?.let { vm.updateWaterGoal(it) } },
                        enabled = wgValid && (wgVal != state.waterGoalMl || state.waterGoalAuto)
                    ) { Text(tr("应用", "Apply")) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = tr(
                            "快捷杯量：${state.waterQuickAmounts.joinToString(" / ") { "${it}ml" }}",
                            "Quick buttons: ${state.waterQuickAmounts.joinToString(" / ") { "${it}ml" }}"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showWaterQuickDialog = true }) { Text(tr("自定义", "Customize")) }
                }
            }
        }

        // ── 提醒通知 ──────────────────────────────────────────────────────
        SectionTitle(icon = Icons.Filled.Notifications, title = tr("智能提醒 (WorkManager)", "Reminders"))

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            Column(modifier = Modifier.padding(Dimens.CardInnerPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("三餐漏记提醒", "Missed Meal Reminders"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(tr("到点仍未记录该餐时才提醒", "Notify only if that meal is still unlogged"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = state.mealReminderEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) ensureNotificationPermissionIfNeeded()
                            vm.setMealReminderEnabled(enabled)
                        }
                    )
                }

                if (state.mealReminderEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val slots = listOf(
                            Triple(0, tr("早餐", "Breakfast"), state.breakfastReminderMin),
                            Triple(1, tr("午餐", "Lunch"), state.lunchReminderMin),
                            Triple(2, tr("晚餐", "Dinner"), state.dinnerReminderMin)
                        )
                        slots.forEach { (slot, label, minOfDay) ->
                            OutlinedButton(
                                onClick = { editingReminderSlot = slot },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Text("$label ${formatMinuteOfDay(minOfDay)}", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("定时饮水提醒", "Hydration Reminders"), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(tr("08:00-22:00 未达标时定期提醒", "Periodic reminders 08:00–22:00 until goal met"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = state.waterReminderEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) ensureNotificationPermissionIfNeeded()
                            vm.setWaterReminderEnabled(enabled)
                        }
                    )
                }

                if (state.waterReminderEnabled) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(60, 90, 120, 180).forEach { interval ->
                            FilterChip(
                                selected = state.waterReminderIntervalMin == interval,
                                onClick = { vm.setWaterReminderIntervalMin(interval) },
                                label = { Text(tr("每 $interval 分钟", "Every $interval min")) }
                            )
                        }
                    }
                }
            }
        }

        // ── AI 食物识别 ───────────────────────────────────────────────────
        SectionTitle(icon = Icons.Filled.SmartToy, title = tr("AI 食物识别", "AI Food Analysis"))

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                ListItem(
                    headlineContent = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tr("AI API 配置", "AI API Configuration"), fontWeight = FontWeight.Medium)
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        color = if (state.aiApiKey.isBlank()) MaterialTheme.colorScheme.outline else successColor,
                                        shape = CircleShape
                                    )
                            )
                        }
                    },
                    supportingContent = {
                        Text(
                            if (state.aiApiKey.isBlank()) {
                                tr("未配置 - 点击设置 API Key (Keystore 加密存储)", "Not configured — tap to set Key (encrypted in Keystore)")
                            } else {
                                tr("模型: ${state.aiModel} · Key 已加密存储", "Model: ${state.aiModel} · Keystore encrypted")
                            }
                        )
                    },
                    trailingContent = { TextButton(onClick = { showAiDialog = true }) { Text(tr("配置", "Configure")) } },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                )
            }
        }

        // ── 数据管理 ──────────────────────────────────────────────────────
        SectionTitle(icon = Icons.Filled.Sync, title = tr("数据备份与恢复", "Backup & Restore"))

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            ListItem(
                headlineContent = { Text(tr("导出数据", "Export Backup"), fontWeight = FontWeight.Medium) },
                supportingContent = {
                    Column {
                        Text(tr("导出饮食、食谱、体重、饮水、设置与缩略图至 ZIP", "Export meals, recipes, weight, water, settings & photos as ZIP"))
                        val (status, msg) = exportStatus
                        if (status != ExportImportStatus.IDLE) {
                            Text(
                                text = msg,
                                color = when (status) {
                                    ExportImportStatus.SUCCESS -> successColor
                                    ExportImportStatus.FAILURE -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                },
                trailingContent = {
                    if (exportStatus.first == ExportImportStatus.RUNNING) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        TextButton(onClick = {
                            val dateStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
                            exportLauncher.launch("MealFlow_$dateStr.zip")
                        }) { Text(tr("导出", "Export")) }
                    }
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            )
        }

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            ListItem(
                headlineContent = { Text(tr("导入数据", "Import Backup"), fontWeight = FontWeight.Medium) },
                supportingContent = {
                    Column {
                        Text(tr("从 ZIP 备份恢复数据（事务原子写入，重复项自动合并）", "Restore from ZIP backup atomically with deduplication"))
                        val (status, msg) = importStatus
                        if (status != ExportImportStatus.IDLE) {
                            Text(
                                text = msg,
                                color = when (status) {
                                    ExportImportStatus.SUCCESS -> successColor
                                    ExportImportStatus.FAILURE -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                },
                trailingContent = {
                    if (importStatus.first == ExportImportStatus.RUNNING) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        TextButton(onClick = {
                            importLauncher.launch(
                                arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")
                            )
                        }) { Text(tr("导入", "Import")) }
                    }
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            )
        }

        // 定时自动本地备份
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            Column(modifier = Modifier.padding(Dimens.CardInnerPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(tr("定时自动本地备份", "Scheduled Local Backup"), fontWeight = FontWeight.Medium)
                        val summaryText = if (state.autoBackupLastTimeMs > 0L) {
                            val dt = remember(state.autoBackupLastTimeMs) {
                                java.time.Instant.ofEpochMilli(state.autoBackupLastTimeMs)
                                    .atZone(java.time.ZoneId.systemDefault())
                                    .toLocalDateTime()
                                    .format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
                            }
                            "$dt · ${state.autoBackupLastStatus}"
                        } else {
                            tr("自动滚动保留最近 N 份 ZIP 备份", "Keep latest N rolling ZIP backups")
                        }
                        Text(
                            summaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = state.autoBackupEnabled,
                        onCheckedChange = { vm.setAutoBackupEnabled(it) }
                    )
                }

                if (state.autoBackupEnabled) {
                    HorizontalDivider()
                    Text(tr("备份周期", "Interval"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(1 to tr("每天", "Daily"), 3 to tr("每3天", "3 days"), 7 to tr("每7天", "7 days"), 14 to tr("每14天", "14 days")).forEach { (days, label) ->
                            FilterChip(
                                selected = state.autoBackupIntervalDays == days,
                                onClick = { vm.setAutoBackupIntervalDays(days) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Text(tr("保留份数", "Keep count"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(3, 5, 10).forEach { count ->
                            FilterChip(
                                selected = state.autoBackupKeepCount == count,
                                onClick = { vm.setAutoBackupKeepCount(count) },
                                label = { Text(tr("$count 份", "$count")) }
                            )
                        }
                    }

                    val folderDisplay = remember(state.autoBackupTreeUri, isZh) {
                        if (state.autoBackupTreeUri.isBlank()) {
                            LocaleHelper.tr(isZh, "应用专属备份目录", "App backup folder")
                        } else {
                            runCatching {
                                Uri.parse(state.autoBackupTreeUri).lastPathSegment
                                    ?.substringAfter(':')
                                    ?.takeIf { it.isNotBlank() }
                            }.getOrNull() ?: LocaleHelper.tr(isZh, "已选自定义目录", "Custom folder")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = tr("位置：$folderDisplay", "Folder: $folderDisplay"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (state.autoBackupTreeUri.isNotBlank()) {
                            TextButton(onClick = { vm.setAutoBackupTreeUri(null) }) { Text(tr("默认", "Default")) }
                        }
                        TextButton(onClick = { autoBackupDirLauncher.launch(null) }) { Text(tr("选择目录", "Folder")) }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (autoBackupRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            OutlinedButton(onClick = { vm.runAutoBackupNow() }) {
                                Text(tr("立即备份", "Backup Now"))
                            }
                        }
                    }
                }
            }
        }

        // 清理未引用照片
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            ListItem(
                headlineContent = { Text(tr("清理未引用照片", "Clean Unreferenced Photos"), fontWeight = FontWeight.Medium) },
                supportingContent = {
                    Column {
                        Text(tr("扫描已被删除记录遗留的缩略图文件（保留活跃与归档引用）", "Scan orphaned meal thumbnails safely"))
                        orphanPhotoState.message?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                },
                trailingContent = {
                    if (orphanPhotoState.isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        TextButton(onClick = { vm.scanOrphanPhotos() }) { Text(tr("扫描", "Scan")) }
                    }
                },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            )
        }

        // ── 关于与科学依据 ────────────────────────────────────────────────
        SectionTitle(icon = Icons.Filled.Info, title = tr("关于与科学依据", "About & Sources"))

        val versionName = remember {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?" }
                .getOrDefault("?")
        }

        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Qsd6917/MealFlow")))
                    }.onFailure {
                        Toast.makeText(
                            context,
                            LocaleHelper.tr(context, "未找到可用的浏览器应用", "No browser app found"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            ListItem(
                headlineContent = { Text(tr("食序 · MealFlow", "MealFlow"), fontWeight = FontWeight.Medium) },
                supportingContent = {
                    Text(tr("GitHub · $versionName · GPLv3", "GitHub · $versionName · GPLv3"))
                },
                leadingContent = { Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.primary) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            )
        }

        ElevatedCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onNavigateToSources() },
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = Dimens.CardElevation)
        ) {
            ListItem(
                headlineContent = { Text(tr("科学文献来源与依据", "Scientific Sources"), fontWeight = FontWeight.Medium) },
                supportingContent = {
                    Text(tr("查看 TDEE、BMI、DRI 与 MET 公式数据出处", "Inspect TDEE, BMI, DRI & MET citations"))
                },
                leadingContent = { Icon(Icons.AutoMirrored.Filled.MenuBook, null, tint = MaterialTheme.colorScheme.primary) },
                trailingContent = { Icon(Icons.Filled.ChevronRight, null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = context.getString(R.string.medical_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }

        Spacer(modifier = Modifier.height(Dimens.SectionSpacing))
    }

    if (orphanPhotoState.showConfirmDialog) {
        val count = orphanPhotoState.scannedFiles.size
        val sizeText = com.example.nutritracker.util.OrphanPhotoCleaner.formatBytes(orphanPhotoState.scannedBytes)
        AlertDialog(
            onDismissRequest = { vm.dismissOrphanConfirm() },
            title = { Text(tr("确认清理未引用照片", "Clean Unreferenced Photos")) },
            text = {
                Text(
                    tr(
                        "发现 $count 张不再被任何餐食记录（含已归档）或待确认识别任务引用的照片，共 $sizeText。清理后不可恢复，是否继续？",
                        "Found $count unreferenced photo(s) totaling $sizeText. This cannot be undone. Continue?"
                    )
                )
            },
            confirmButton = {
                Button(onClick = { vm.cleanOrphanPhotos() }) { Text(tr("清理", "Clean")) }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissOrphanConfirm() }) { Text(tr("取消", "Cancel")) }
            }
        )
    }

    pendingImportUri?.let { uri ->
        var incDiet by remember(uri) { mutableStateOf(true) }
        var incActivityWater by remember(uri) { mutableStateOf(true) }
        var incUserWeight by remember(uri) { mutableStateOf(true) }
        var incSettings by remember(uri) { mutableStateOf(true) }
        var skipDups by remember(uri) { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            title = { Text(tr("选择导入模块", "Select Modules to Import")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { incDiet = !incDiet }) {
                        Checkbox(checked = incDiet, onCheckedChange = { incDiet = it })
                        Text(tr("食物库、饮食记录与食谱", "Foods, Meals & Recipes"))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { incActivityWater = !incActivityWater }) {
                        Checkbox(checked = incActivityWater, onCheckedChange = { incActivityWater = it })
                        Text(tr("运动与饮水记录", "Activities & Water"))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { incUserWeight = !incUserWeight }) {
                        Checkbox(checked = incUserWeight, onCheckedChange = { incUserWeight = it })
                        Text(tr("个人资料与体重记录", "Profile & Weight Logs"))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { incSettings = !incSettings }) {
                        Checkbox(checked = incSettings, onCheckedChange = { incSettings = it })
                        Text(tr("应用设置", "App Settings"))
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { skipDups = !skipDups }) {
                        Checkbox(checked = skipDups, onCheckedChange = { skipDups = it })
                        Text(tr("合并模式（跳过重复记录）", "Merge mode (skip duplicates)"))
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = incDiet || incActivityWater || incUserWeight || incSettings,
                    onClick = {
                        vm.importData(
                            uri,
                            com.example.nutritracker.data.ImportScope(
                                includeDiet = incDiet,
                                includeActivityAndWater = incActivityWater,
                                includeUserAndWeights = incUserWeight,
                                includeSettings = incSettings,
                                skipDuplicateRecords = skipDups
                            )
                        )
                        pendingImportUri = null
                    }
                ) { Text(tr("开始导入", "Import")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportUri = null }) { Text(tr("取消", "Cancel")) }
            }
        )
    }

    if (showMacroDialog) {
        MacroDialog(
            carbPct = state.carbPct,
            fatPct = state.fatPct,
            proteinPct = state.proteinPct,
            onDismiss = { showMacroDialog = false },
            onConfirm = { c, f, p ->
                vm.updateMacros(c, f, p)
                showMacroDialog = false
            }
        )
    }

    if (showAiDialog) {
        AiConfigDialog(
            apiKey = state.aiApiKey,
            baseUrl = state.aiBaseUrl,
            model = state.aiModel,
            onDismiss = { showAiDialog = false },
            onConfirm = { key, url, model ->
                vm.updateAiConfig(key, url, model)
                showAiDialog = false
            },
            vm = vm
        )
    }

    if (showWaterQuickDialog) {
        var amountsText by remember { mutableStateOf(state.waterQuickAmounts.joinToString(",")) }
        val parsed = amountsText.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 10..5000 }.distinct()
        AlertDialog(
            onDismissRequest = { showWaterQuickDialog = false },
            title = { Text(tr("自定义饮水快捷按钮 (ml)", "Quick Water Buttons (ml)")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        tr("用英文逗号分隔 1~5 个数值（范围 10~5000 ml）", "Enter 1–5 comma-separated amounts (10–5000 ml)"),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = amountsText,
                        onValueChange = { amountsText = it },
                        singleLine = true,
                        label = { Text(tr("如 150,250,350,500", "e.g. 150,250,350,500")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { vm.updateWaterQuickAmounts(parsed); showWaterQuickDialog = false },
                    enabled = parsed.isNotEmpty()
                ) { Text(tr("保存", "Save")) }
            },
            dismissButton = { TextButton(onClick = { showWaterQuickDialog = false }) { Text(tr("取消", "Cancel")) } }
        )
    }

    editingReminderSlot?.let { slot ->
        val initialMin = when (slot) {
            0 -> state.breakfastReminderMin
            1 -> state.lunchReminderMin
            else -> state.dinnerReminderMin
        }
        val timePickerState = rememberTimePickerState(
            initialHour = initialMin / 60,
            initialMinute = initialMin % 60,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { editingReminderSlot = null },
            title = { Text(tr("设置提醒时间", "Set Reminder Time")) },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(onClick = {
                    val mins = timePickerState.hour * 60 + timePickerState.minute
                    when (slot) {
                        0 -> vm.setBreakfastReminderMin(mins)
                        1 -> vm.setLunchReminderMin(mins)
                        else -> vm.setDinnerReminderMin(mins)
                    }
                    editingReminderSlot = null
                }) { Text(tr("确定", "Confirm")) }
            },
            dismissButton = { TextButton(onClick = { editingReminderSlot = null }) { Text(tr("取消", "Cancel")) } }
        )
    }
}

private fun formatMinuteOfDay(min: Int): String {
    val safe = min.coerceIn(0, 1439)
    return String.format(Locale.US, "%02d:%02d", safe / 60, safe % 60)
}

@Composable
private fun MacroDialog(
    carbPct: Double,
    fatPct: Double,
    proteinPct: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double, Double, Double) -> Unit
) {
    var c by remember { mutableStateOf((carbPct * 100).roundToInt().toString()) }
    var f by remember { mutableStateOf((fatPct * 100).roundToInt().toString()) }
    var p by remember { mutableStateOf((proteinPct * 100).roundToInt().toString()) }

    val cInt = c.toIntOrNull()
    val fInt = f.toIntOrNull()
    val pInt = p.toIntOrNull()
    val valid = cInt != null && fInt != null && pInt != null && cInt >= 0 && fInt >= 0 && pInt >= 0 && (cInt + fInt + pInt) == 100
    val total = (cInt ?: 0) + (fInt ?: 0) + (pInt ?: 0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("宏量分配 (%)", "Macro Split (%)"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = c, onValueChange = { c = it }, label = { Text(tr("碳水 %", "Carbs %")) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(
                    value = f, onValueChange = { f = it }, label = { Text(tr("脂肪 %", "Fat %")) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(
                    value = p, onValueChange = { p = it }, label = { Text(tr("蛋白质 %", "Protein %")) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                if (!valid) {
                    Text(
                        tr("总计: $total% (每项需非负且总和为 100%)", "Total: $total% (all must be >= 0 and sum to 100%)"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm((cInt ?: 60) / 100.0, (fInt ?: 25) / 100.0, (pInt ?: 15) / 100.0) },
                enabled = valid
            ) { Text(tr("保存", "Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("取消", "Cancel")) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}

@Composable
private fun AiConfigDialog(
    apiKey: String,
    baseUrl: String,
    model: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit,
    vm: SettingsViewModel
) {
    var key by remember { mutableStateOf(apiKey) }
    var url by remember { mutableStateOf(baseUrl) }
    var mdl by remember { mutableStateOf(model) }
    var showKey by remember { mutableStateOf(false) }
    val testState by vm.testState.collectAsStateWithLifecycle()

    AlertDialog(
        onDismissRequest = { vm.resetTestState(); onDismiss() },
        title = { Text(tr("AI API 配置", "AI API Configuration"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    tr("配置兼容 OpenAI /chat/completions 接口的多模态模型", "Configure an OpenAI-compatible /chat/completions vision model"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("API Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = null)
                        }
                    }
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Base URL") },
                    placeholder = {
                        Text(
                            text = "https://api.openai.com/v1",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = mdl,
                    onValueChange = { mdl = it },
                    label = { Text(tr("模型名称", "Model Name")) },
                    placeholder = {
                        Text(
                            text = "gpt-4o-mini / qwen-vl-plus",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val canTest = key.isNotBlank() && url.isNotBlank() && mdl.isNotBlank()
                val (status, message) = testState

                OutlinedButton(
                    onClick = { vm.testAiConnection(key, url, mdl) },
                    enabled = canTest && status != TestStatus.TESTING,
                    modifier = Modifier.fillMaxWidth(),
                    border = ButtonDefaults.outlinedButtonBorder(enabled = canTest).copy(
                        brush = SolidColor(
                            when (status) {
                                TestStatus.SUCCESS -> MaterialTheme.colorScheme.primary
                                TestStatus.FAILURE -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.outline
                            }
                        )
                    )
                ) {
                    if (status == TestStatus.TESTING) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(tr("测试中...", "Testing..."))
                    } else {
                        Icon(
                            when (status) {
                                TestStatus.SUCCESS -> Icons.Filled.CheckCircle
                                TestStatus.FAILURE -> Icons.Filled.Error
                                else -> Icons.Filled.NetworkCheck
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            when (status) {
                                TestStatus.SUCCESS -> tr("测试通过", "Connected")
                                TestStatus.FAILURE -> tr("重新测试", "Retry Test")
                                else -> tr("测试连接", "Test Connection")
                            }
                        )
                    }
                }

                if (status != TestStatus.IDLE && message.isNotBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = when (status) {
                                TestStatus.SUCCESS -> MaterialTheme.colorScheme.primaryContainer
                                TestStatus.FAILURE -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        )
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = when (status) {
                                TestStatus.SUCCESS -> MaterialTheme.colorScheme.onPrimaryContainer
                                TestStatus.FAILURE -> MaterialTheme.colorScheme.onErrorContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { vm.resetTestState(); onConfirm(key, url, mdl) },
                enabled = key.isNotBlank()
            ) { Text(tr("保存", "Save")) }
        },
        dismissButton = {
            TextButton(onClick = { vm.resetTestState(); onDismiss() }) { Text(tr("取消", "Cancel")) }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    )
}

@Composable
private fun SectionTitle(icon: ImageVector, title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(18.dp)
                .background(color = MaterialTheme.colorScheme.primary, shape = CircleShape)
        )
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    }
}
