package com.localhub.app.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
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
fun CollectionsScreen(onOpenEntry: (Long) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by Repository.version.collectAsState()
    var collections by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var candidates by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var showBuilder by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

    LaunchedEffect(version) {
        collections = runCatching { Repository.list(type = Entry.TYPE_COLLECTION, limit = 300) }.getOrDefault(emptyList())
        candidates = runCatching { Repository.list(limit = 800) }.getOrDefault(emptyList())
            .filter { it.type != Entry.TYPE_COLLECTION }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "合集",
            onBack = onBack,
            actions = {
                TextButton(onClick = {
                    showBuilder = !showBuilder
                    if (!showBuilder) {
                        title = ""
                        selectedIds = emptySet()
                    }
                }) { Text(if (showBuilder) "取消" else "新建") }
            },
        )
        if (showBuilder) {
            Column(Modifier.fillMaxSize()) {
                Text(
                    "把一组图片、视频或文件放在一起；成员仍然可以单独打开和搜索。",
                    Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                )
                TextField(
                    value = title,
                    onValueChange = { title = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    label = { Text("合集名称") },
                    placeholder = { Text("例如：旅行相册、某套课程") },
                    singleLine = true,
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Button(onClick = {
                        if (title.isBlank()) {
                            Toast.makeText(context, "先填合集名称", Toast.LENGTH_SHORT).show()
                        } else if (selectedIds.isEmpty()) {
                            Toast.makeText(context, "至少选择一条内容", Toast.LENGTH_SHORT).show()
                        } else {
                            scope.launch {
                                val id = Repository.createCollection(title, selectedIds.toList())
                                if (id > 0) {
                                    showBuilder = false
                                    title = ""
                                    selectedIds = emptySet()
                                    Toast.makeText(context, "合集已创建", Toast.LENGTH_SHORT).show()
                                    onOpenEntry(id)
                                } else Toast.makeText(context, "创建失败，请查看日志", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) { Text("创建合集") }
                    Text("已选 ${selectedIds.size} 条", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                }
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    if (candidates.isEmpty()) {
                        item { EmptyState("没有可选内容", "先导入或新建条目，再来创建合集") }
                    } else {
                        items(candidates, key = { it.id }) { entry ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    selectedIds = if (entry.id in selectedIds) selectedIds - entry.id else selectedIds + entry.id
                                }.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = entry.id in selectedIds,
                                    onCheckedChange = { checked ->
                                        selectedIds = if (checked) selectedIds + entry.id else selectedIds - entry.id
                                    },
                                )
                                EntryThumb(entry, Modifier.padding(start = 4.dp).size(44.dp))
                                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                    Text(entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                    Text(entry.description.ifBlank { entry.remark }.ifBlank { entry.categoryPath },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                                        maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                if (collections.isEmpty()) {
                    item { EmptyState("还没有合集", "点右上角新建，把一组图片、视频或文件放在一起") }
                } else {
                    items(collections, key = { it.id }) { entry ->
                        EntryRow(entry, onClick = { onOpenEntry(entry.id) })
                    }
                }
            }
        }
    }
}
