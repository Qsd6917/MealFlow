package com.example.nutritracker.feature.meal

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.nutritracker.data.entity.Meal
import com.example.nutritracker.util.tr

data class DishTemplateItem(
    val meal: Meal,
    val displayName: String,
    val pinned: Boolean,
    val hidden: Boolean
)

@Composable
fun DishTemplateManageDialog(
    items: List<DishTemplateItem>,
    onTogglePin: (String) -> Unit,
    onToggleHidden: (String) -> Unit,
    onRename: (dishName: String, newAlias: String) -> Unit,
    onDismiss: () -> Unit
) {
    var renamingTarget by remember { mutableStateOf<DishTemplateItem?>(null) }

    val visibleItems = remember(items) { items.filterNot { it.hidden } }
    val hiddenItems = remember(items) { items.filter { it.hidden } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("管理常用复用模板", "Manage Dish Templates")) },
        text = {
            if (items.isEmpty()) {
                Text(
                    tr("暂无历史组合菜模板", "No saved dish templates yet"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (visibleItems.isNotEmpty()) {
                        items(visibleItems, key = { "v_${it.meal.name}" }) { item ->
                            DishTemplateRow(
                                item = item,
                                onTogglePin = { onTogglePin(item.meal.name) },
                                onRename = { renamingTarget = item },
                                onToggleHidden = { onToggleHidden(item.meal.name) }
                            )
                        }
                    }
                    if (hiddenItems.isNotEmpty()) {
                        item(key = "hidden_header") {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                tr("已隐藏 (${hiddenItems.size})", "Hidden (${hiddenItems.size})"),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                        items(hiddenItems, key = { "h_${it.meal.name}" }) { item ->
                            DishTemplateRow(
                                item = item,
                                onTogglePin = { onTogglePin(item.meal.name) },
                                onRename = { renamingTarget = item },
                                onToggleHidden = { onToggleHidden(item.meal.name) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("完成", "Done")) }
        }
    )

    renamingTarget?.let { target ->
        var aliasText by remember(target.meal.name) { mutableStateOf(target.displayName) }
        AlertDialog(
            onDismissRequest = { renamingTarget = null },
            title = { Text(tr("重命名模板", "Rename Template")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = aliasText,
                        onValueChange = { aliasText = it },
                        label = { Text(tr("显示名称", "Display name")) },
                        placeholder = {
                            Text(
                                target.meal.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (target.displayName != target.meal.name) {
                        Text(
                            tr("原菜名：${target.meal.name}（留空可恢复）", "Original: ${target.meal.name} (leave empty to reset)"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRename(target.meal.name, aliasText)
                    renamingTarget = null
                }) { Text(tr("保存", "Save")) }
            },
            dismissButton = {
                TextButton(onClick = { renamingTarget = null }) { Text(tr("取消", "Cancel")) }
            }
        )
    }
}

@Composable
private fun DishTemplateRow(
    item: DishTemplateItem,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onToggleHidden: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (item.hidden) MaterialTheme.colorScheme.surfaceContainerLowest
        else MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (item.pinned) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (item.hidden) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.displayName != item.meal.name) {
                    Text(
                        text = tr("原名：${item.meal.name}", "Orig: ${item.meal.name}"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!item.hidden) {
                IconButton(onClick = onTogglePin, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (item.pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (item.pinned) tr("取消置顶", "Unpin") else tr("置顶", "Pin"),
                        tint = if (item.pinned) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onRename, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = tr("重命名", "Rename"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(onClick = onToggleHidden, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (item.hidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                    contentDescription = if (item.hidden) tr("恢复显示", "Restore") else tr("隐藏", "Hide"),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
