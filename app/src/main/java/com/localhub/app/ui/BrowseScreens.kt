package com.localhub.app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import kotlinx.coroutines.launch

@Composable
fun TagsScreen(onOpenTag: (String) -> Unit, onBack: () -> Unit) {
    var tags by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    val version by Repository.version.collectAsState()
    LaunchedEffect(version) { tags = runCatching { Repository.allTags() }.getOrDefault(emptyList()) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("标签", onBack = onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
            if (tags.isEmpty()) item { EmptyState("还没有标签", "编辑笔记或条目时加上标签，这里会汇总") }
            else items(tags, key = { it.first }) { (name, count) ->
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), onClick = { onOpenTag(name) }) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("#$name", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text("$count 条", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineScreen(onOpenEntry: (Long) -> Unit, onBack: () -> Unit) {
    var entries by remember { mutableStateOf<List<Entry>>(emptyList()) }
    val version by Repository.version.collectAsState()
    LaunchedEffect(version) { entries = runCatching { Repository.timeline() }.getOrDefault(emptyList()) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("时间线", onBack = onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (entries.isEmpty()) item { EmptyState("时间线还是空的", "导入或记录内容后会按时间排列") }
            else {
                entries.groupBy { formatDay(it.createdAt) }.forEach { (day, list) ->
                    item(key = "day-$day") { SectionTitle(day) }
                    items(list, key = { it.id }) { e -> EntryRow(e, onClick = { onOpenEntry(e.id) }) }
                }
            }
        }
    }
}

@Composable
fun TrashScreen(onOpenEntry: (Long) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by Repository.version.collectAsState()
    var entries by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var purgeId by remember { mutableStateOf<Long?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    LaunchedEffect(version) { entries = runCatching { Repository.list(trash = true) }.getOrDefault(emptyList()) }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("回收站", onBack = onBack, actions = {
            if (entries.isNotEmpty()) IconButton(onClick = { confirmEmpty = true }) {
                Icon(Icons.Outlined.Delete, contentDescription = "清空回收站")
            }
        })
        Text("删除的内容会留在这里，可恢复或彻底删除。", Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
            if (entries.isEmpty()) item { EmptyState("回收站是空的", "删除的内容先来这里，不会直接消失") }
            else items(entries, key = { it.id }) { e ->
                EntryRow(e, onClick = { scope.launch { Repository.restore(e.id); Toast.makeText(context, "已恢复", Toast.LENGTH_SHORT).show() } }) {
                    Row {
                        IconButton(onClick = { scope.launch { Repository.restore(e.id) } }) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "恢复", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { purgeId = e.id }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "彻底删除", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
    if (purgeId != null) {
        AlertDialog(
            onDismissRequest = { purgeId = null },
            title = { Text("彻底删除？") },
            text = { Text("这条记录和它在本应用里的文件将被永久删除，无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    val id = purgeId; purgeId = null
                    if (id != null) scope.launch { Repository.purge(id); Toast.makeText(context, "已删除", Toast.LENGTH_SHORT).show() }
                }) { Text("彻底删除") }
            },
            dismissButton = { TextButton(onClick = { purgeId = null }) { Text("取消") } },
        )
    }
    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("清空回收站？") },
            text = { Text("所有已删除内容会被永久清除。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmEmpty = false
                    scope.launch { val n = Repository.emptyTrash(); Toast.makeText(context, "已清理 $n 条", Toast.LENGTH_SHORT).show() }
                }) { Text("清空") }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text("取消") } },
        )
    }
}

@Composable
fun RemindersScreen(onOpenEntry: (Long) -> Unit, onBack: () -> Unit) {
    var all by remember { mutableStateOf<List<Entry>>(emptyList()) }
    val version by Repository.version.collectAsState()
    LaunchedEffect(version) { all = runCatching { Repository.list(limit = 1000) }.getOrDefault(emptyList()) }
    val reminders = all.filter { it.reminderAt != null }.sortedBy { it.reminderAt }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("提醒", onBack = onBack)
        Text("提醒依赖系统通知权限；若没有响，请检查系统通知设置。", Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
            if (reminders.isEmpty()) item { EmptyState("还没有提醒", "打开任意条目，点“提醒”设置时间") }
            else items(reminders, key = { it.id }) { e ->
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), onClick = { onOpenEntry(e.id) }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Text(formatFullDate(e.reminderAt!!), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }
}
