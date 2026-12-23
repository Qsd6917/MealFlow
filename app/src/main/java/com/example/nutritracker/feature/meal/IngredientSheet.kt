package com.example.nutritracker.feature.meal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.nutritracker.data.entity.IntakeType
import com.example.nutritracker.ui.components.mealTypeLabel
import java.time.LocalDate

@Composable
fun IngredientSheet(vm: AddMealViewModel, type: IntakeType, date: LocalDate,
                    ai: () -> Unit, saved: () -> Unit) {
    val library by vm.library.collectAsStateWithLifecycle(emptyList())
    val allTemplates by vm.allDishTemplates.collectAsStateWithLifecycle()
    val visibleTemplates = remember(allTemplates) { allTemplates.filterNot { it.hidden } }
    var showTemplateManager by remember { mutableStateOf(false) }
    val rows = vm.draft
    var eaten by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var accept by remember(rows) { mutableStateOf(false) }
    var openIndices by remember { mutableStateOf(setOf<Int>()) }
    LaunchedEffect(rows.isEmpty()) {
        if (rows.isEmpty()) openIndices = emptySet()
    }
    val modes=listOf("智能解析","仅本地","AI 解析")
    val groups=rows.map { it.dish }.filter { it.isNotBlank() }.distinct()
    val grouped=groups.isNotEmpty()
    val valid=(!grouped || (vm.ratio>0 && vm.ratio<=1 && (vm.cooked.isBlank() || (vm.cooked.toDoubleOrNull() ?: 0.0) in 0.1..100000.0)))
    val pending = rows.count { it.total == null }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        if (rows.isEmpty()) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    OutlinedTextField(vm.importText, { vm.importText = it }, modifier = Modifier.fillMaxWidth(),
                        enabled=!vm.busy, minLines = 4, maxLines = 9, shape = RoundedCornerShape(18.dp))
                }
                item { Text("每项用空格、逗号或换行隔开。支持克数前置、语音输入和包装热量。未注明每百克时，按整份计算。",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                item {
                    Row {
                        if (vm.busy) LinearProgressIndicator(Modifier.weight(1f)) else if (vm.importText.isBlank()) TextButton(onClick = { vm.importText = IngredientParser.example }) { Text("试用示例") }
                        else TextButton(onClick = { vm.importText = "" }) { Text("清空") }
                        Spacer(Modifier.weight(1f))
                        Box {
                            TextButton(enabled=!vm.busy,onClick={menu=true}) { Text(modes[vm.mode]+" ⌄") }
                            DropdownMenu(menu,{menu=false}) {
                                modes.forEachIndexed { i,label -> DropdownMenuItem({Text(label)}, {vm.mode=i;menu=false}) }
                            }
                        }
                    }
                }
                if (vm.importText.isBlank() && !vm.busy && allTemplates.isNotEmpty()) item {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "常用复用",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { showTemplateManager = true }) {
                                Text("管理")
                            }
                        }
                        visibleTemplates.take(6).forEach { item ->
                            TextButton(onClick = { vm.reuse(item.meal) }) {
                                if (item.pinned) {
                                    Icon(
                                        Icons.Filled.PushPin,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp).padding(end = 2.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text("复用 · " + item.displayName)
                            }
                        }
                    }
                }
            }
            Button(onClick = { focus.clearFocus(); vm.preview(library) },
                enabled = !vm.busy && vm.importText.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).height(52.dp)) {
                Text(if(vm.busy) "正在解析…" else "生成预览")
            }
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Column {
                        if(vm.notice.isNotBlank()) Text(vm.notice,style=MaterialTheme.typography.bodySmall)
                        OutlinedTextField(groups.singleOrNull().orEmpty(), { title ->
                            vm.review(rows.map { it.copy(dish=title) })
                        }, label={Text(if(groups.size>1) "填写名称合并全部" else "菜名 · 留空分别记录")},singleLine=true,modifier=Modifier.fillMaxWidth())
                        if(grouped) {
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                val keyboard=KeyboardOptions(keyboardType=KeyboardType.Decimal)
                                OutlinedTextField(vm.percent,{eaten="";vm.percent=it},label={Text("食用 %")},keyboardOptions=keyboard,modifier=Modifier.weight(1f))
                                if(groups.size==1) OutlinedTextField(vm.cooked,{eaten="";vm.cooked=it},label={Text("成品 g · 可选")},keyboardOptions=keyboard,modifier=Modifier.weight(1f))
                            }
                            Row {
                                listOf("25","50","100").forEach { n -> TextButton({eaten="";vm.percent=n}) { Text(n+"%") } }
                                TextButton({vm.review(rows.map { it.copy(dish="") })}) { Text("拆分") }
                            }
                            if(vm.cooked.toDoubleOrNull()?.let { it>0 }==true) OutlinedTextField(
                                eaten,
                                { value ->
                                    eaten=value
                                    value.toDoubleOrNull()?.let { vm.percent=IngredientParser.fmt(100*it/vm.cooked.toDouble()) }
                                },
                                label={Text("实际食用 g · 可选")},
                                singleLine=true,
                                modifier=Modifier.fillMaxWidth(),
                                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal)
                            )
                            Text("整份已知 %.1f 千卡".format(rows.filter { it.dish.isNotBlank() }.sumOf { it.total ?: 0.0 }))
                            if (!valid) {
                                val reason = when {
                                    vm.cooked.isNotBlank() && (vm.cooked.toDoubleOrNull() ?: 0.0) !in 0.1..100000.0 ->
                                        "成品重量需在 0.1–100000 g 之间"
                                    else -> "食用比例需在 0–100% 之间"
                                }
                                Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
                itemsIndexed(rows) { i,row ->
                    val open = i in openIndices || row.name.isBlank()
                    if(!open) Surface(onClick={openIndices = openIndices + i},shape=RoundedCornerShape(16.dp),color=MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(Modifier.fillMaxWidth().padding(16.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(row.name+"  "+row.grams+(if(row.grams.isBlank()) "" else if(row.volume) " ml" else " g"))
                                Text(listOf(row.dish,row.note).filter { it.isNotBlank() }.joinToString(" · "),style=MaterialTheme.typography.labelSmall)
                            }
                            Text((row.total?.let { "%.1f 千卡".format(it) } ?: "待补")+"  ›")
                        }
                    } else Column {
                    IngredientCard(row, !vm.saving,
                        change = { next -> vm.review(vm.draft.toMutableList().apply { set(i,next) }) },
                        remove = {
                            openIndices = openIndices.filter { it != i }.map { if (it > i) it - 1 else it }.toSet()
                            vm.review(vm.draft.filterIndexed { index,_ -> index != i })
                        })
                    Row {
                        TextButton({openIndices = openIndices - i}) { Text("收起") }
                        if(grouped) TextButton({vm.review(rows.mapIndexed { j,r -> if(i==j) r.copy(dish=if(r.dish.isBlank()) groups.first() else "") else r })}) { Text(if(row.dish.isBlank()) "加入菜品" else "单独记录") }
                    }
                    }
                }
                item { TextButton({
                    val newIdx = rows.size
                    openIndices = openIndices + newIdx
                    vm.review(rows+IngredientDraft("","","",dish=groups.singleOrNull().orEmpty()))
                }) { Text("＋ 添加食材") } }
            }
            if(pending>0) Row(verticalAlignment=Alignment.CenterVertically) {
                Checkbox(accept,{accept=it})
                Text("本次不计入待补项的热量",style=MaterialTheme.typography.bodySmall)
            }
            if (vm.failure) Text("未能保存，记录未写入，请重试", color = MaterialTheme.colorScheme.error)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(if (pending > 0) "已知小计 · ${pending} 项待补" else "本餐合计", style = MaterialTheme.typography.labelMedium)
                    Text("%.1f 千卡".format(rows.sumOf { (it.total ?: 0.0)*if(it.dish.isBlank()) 1.0 else vm.ratio }), fontWeight = FontWeight.Bold)
                }
                Button(onClick = { vm.saveDraft(type,date,saved) }, enabled = valid && pending<rows.size && (pending == 0 || accept) && !vm.saving) {
                    Text(if (vm.saving) "保存中" else "确认记录 · ${mealTypeLabel(type)}")
                }
            }
        }
    }

    if (showTemplateManager) {
        DishTemplateManageDialog(
            items = allTemplates,
            onTogglePin = { vm.toggleDishPin(it) },
            onToggleHidden = { vm.toggleDishHidden(it) },
            onRename = { name, alias -> vm.renameDishTemplate(name, alias) },
            onDismiss = { showTemplateManager = false }
        )
    }
}

@Composable
private fun IngredientCard(row: IngredientDraft, enabled:Boolean, change:(IngredientDraft)->Unit, remove:()->Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.text.BasicTextField(row.name, { change(row.copy(name=it, food=null,note="自定义")) },
                    modifier = Modifier.weight(1f), enabled=enabled, singleLine=true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color=colors.onSurface,fontWeight=FontWeight.Bold))
                Text(row.total?.let { "%.1f 千卡".format(it) } ?: "待补充",
                    color=if (row.total == null) colors.error else colors.primary)
                IconButton(onClick=remove, enabled=enabled, modifier=Modifier.size(40.dp)) {
                    Icon(Icons.Default.Close,"移除${row.name}",Modifier.size(18.dp))
                }
            }
            Text(row.note, style=MaterialTheme.typography.labelSmall, color=colors.onSurfaceVariant)
            val candidates = remember(row.name, row.note) {
                if (row.note.contains("输入标注") || row.note.contains("个人食物库")) emptyList()
                else FoodReferenceDb.findAmbiguityCandidates(row.name, limit = 4)
            }
            if (candidates.isNotEmpty()) {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                ) {
                    candidates.forEach { candidate ->
                        val selected = row.food?.name == candidate.name
                        FilterChip(
                            selected = selected,
                            enabled = enabled,
                            onClick = {
                                change(
                                    row.copy(
                                        energy = IngredientParser.fmt(candidate.energyKcal100),
                                        kj = false,
                                        whole = false,
                                        food = candidate,
                                        note = "参考食物库 · ${candidate.name}"
                                    )
                                )
                            },
                            label = {
                                Text(
                                    "${candidate.name.take(8)} ${IngredientParser.fmt(candidate.energyKcal100)}",
                                    maxLines = 1,
                                    softWrap = false,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                val keyboard = KeyboardOptions(keyboardType=KeyboardType.Decimal)
                OutlinedTextField(row.grams, { change(row.copy(grams=it,note="手动调整")) },
                    label={Text(if(row.volume) "体积 ml" else "重量 g")}, singleLine=true, keyboardOptions=keyboard,
                    modifier=Modifier.weight(1f), enabled=enabled)
                OutlinedTextField(row.energy, { change(row.copy(energy=it,note="手动调整")) },
                    label={Text((if(row.whole) "整份" else if(row.volume) "每100ml" else "每100g") + if(row.kj) " 千焦" else " 千卡")},
                    singleLine=true, keyboardOptions=keyboard, modifier=Modifier.weight(1.4f), enabled=enabled)
            }
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick={change(row.copy(volume=!row.volume,grams="",energy="",food=null,note="请重新填写"))}, enabled=enabled) { Text(if(row.volume) "改用 g" else "改用 ml", maxLines=1, softWrap=false) }
                TextButton(onClick={change(row.toggleWhole())}, enabled=enabled) {
                    Text(if(row.whole) "按百单位填" else "改按整份填", maxLines=1, softWrap=false)
                }
                TextButton(onClick={change(row.toggleKj())}, enabled=enabled) {
                    Text(if(row.kj) "改填千卡" else "改填千焦", maxLines=1, softWrap=false)
                }
            }
        }
    }
}
