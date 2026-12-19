package com.localhub.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import com.localhub.app.data.Taxonomy
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun LibraryScreen(
    initialType: String? = null,
    initialCategory: String? = null,
    onOpenEntry: (Long) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by Repository.version.collectAsState()
    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var entries by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var categories by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var pendingUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var batchEditOpen by remember { mutableStateOf(false) }
    var deleteConfirmOpen by remember { mutableStateOf(false) }

    fun toggleSelection(id: Long) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    LaunchedEffect(selectedType, selectedCategory, version) {
        entries = runCatching { Repository.list(selectedType, category = selectedCategory) }.getOrDefault(emptyList())
    }
    LaunchedEffect(version) {
        categories = runCatching { Repository.allCategories() }.getOrDefault(emptyList())
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) pendingUris = uris
    }

    fun importPending(description: String, tags: String, category: String, sourceUrl: String, remark: String) {
        val uris = pendingUris
        if (uris.isEmpty() || importing) return
        pendingUris = emptyList()
        scope.launch {
            importing = true
            var added = 0
            var duplicate = 0
            var failed = 0
            var firstError: String? = null
            uris.forEach { uri ->
                val result = Repository.importUri(uri, description = description, tags = tags, category = category, sourceUrl = sourceUrl, remark = remark)
                when {
                    result.id > 0 && result.duplicate -> duplicate++
                    result.id > 0 -> added++
                    else -> {
                        failed++
                        if (firstError == null) firstError = result.error
                    }
                }
            }
            importing = false
            val message = buildString {
                append("入库完成：新增 $added")
                if (duplicate > 0) append("，跳过重复 $duplicate")
                if (failed > 0) append("，失败 $failed")
                if (!firstError.isNullOrBlank()) append("；原因：${firstError.take(80)}")
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        Toast.makeText(context, if (hasAllFiles(context)) "已授权，可以再点一次扫描" else "未授权，仍可使用导入", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            when (selectedType) {
                Entry.TYPE_IMAGE -> "相册"
                Entry.TYPE_VIDEO -> "视频"
                Entry.TYPE_AUDIO -> "音频"
                Entry.TYPE_DOCUMENT -> "文档"
                Entry.TYPE_FILE -> "文件"
                else -> "资料库"
            },
            onBack = onBack,
            actions = {
                if (selectionMode) {
                    TextButton(onClick = {
                        selectionMode = false
                        selectedIds = emptySet()
                    }) { Text("完成") }
                } else {
                    TextButton(onClick = { selectionMode = true }) { Text("选择") }
                    IconButton(onClick = { runCatching { importLauncher.launch(arrayOf("*/*")) } }) {
                        Icon(Icons.Outlined.Add, contentDescription = "导入")
                    }
                    IconButton(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !hasAllFiles(context)) {
                            runCatching {
                                permissionLauncher.launch(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")))
                            }.onFailure { Toast.makeText(context, "无法打开授权页，仍可使用导入", Toast.LENGTH_SHORT).show() }
                        } else {
                            scope.launch {
                                scanning = true
                                val count = Repository.addScannedFiles()
                                scanning = false
                                Toast.makeText(context, "扫描完成，新增 $count 条", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "扫描公共目录")
                    }
                }
            },
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(null to "全部", Entry.TYPE_IMAGE to "图片", Entry.TYPE_VIDEO to "视频",
                Entry.TYPE_AUDIO to "音频", Entry.TYPE_DOCUMENT to "文档", Entry.TYPE_FILE to "文件",
                Entry.TYPE_NOTE to "笔记", Entry.TYPE_MEMO to "备忘").forEach { (t, label) ->
                TagChip(label, selected = selectedType == t) { selectedType = t }
            }
        }
        if (categories.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TagChip("全部分类", selected = selectedCategory == null) { selectedCategory = null }
                categories.take(30).forEach { (name, count) ->
                    TagChip("${Taxonomy.display(name)} $count", selected = selectedCategory == name) {
                        selectedCategory = if (selectedCategory == name) null else name
                    }
                }
            }
        }
        if (selectionMode) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("已选 ${selectedIds.size}", style = MaterialTheme.typography.labelSmall)
                TextButton(onClick = {
                    selectedIds = if (selectedIds.size == entries.size) emptySet() else entries.map { it.id }.toSet()
                }) { Text(if (selectedIds.size == entries.size) "取消全选" else "全选") }
                TextButton(onClick = { if (selectedIds.isNotEmpty()) batchEditOpen = true }, enabled = selectedIds.isNotEmpty()) { Text("标签/分类") }
                TextButton(onClick = {
                    if (selectedIds.isEmpty()) return@TextButton
                    scope.launch {
                        var ok = 0
                        selectedIds.forEach { if (Repository.setPrivate(it, true)) ok++ }
                        Toast.makeText(context, "已移入隐私 $ok 条", Toast.LENGTH_SHORT).show()
                        selectedIds = emptySet()
                        selectionMode = false
                    }
                }, enabled = selectedIds.isNotEmpty()) { Text("移入隐私") }
                TextButton(onClick = { if (selectedIds.isNotEmpty()) deleteConfirmOpen = true }, enabled = selectedIds.isNotEmpty()) { Text("删除") }
            }
        }
        if (scanning || importing) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.padding(end = 10.dp), strokeWidth = 2.dp)
                Text(if (scanning) "正在扫描公共目录…" else "正在入库，请稍等…", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (selectedType == Entry.TYPE_IMAGE && entries.isNotEmpty()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(entries, key = { it.id }) { entry ->
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { if (selectionMode) toggleSelection(entry.id) else onOpenEntry(entry.id) },
                    ) {
                        if (entry.filePath != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(File(entry.filePath)).crossfade(true).build(),
                                contentDescription = entry.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.align(Alignment.Center))
                        }
                        if (selectionMode) {
                            Checkbox(
                                checked = entry.id in selectedIds,
                                onCheckedChange = { toggleSelection(entry.id) },
                                modifier = Modifier.align(Alignment.TopStart).padding(2.dp),
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
                if (entries.isEmpty()) {
                    item {
                        EmptyState("这里还没有内容", "导入文件，或授权后扫描手机公共目录") {
                            Button(onClick = { runCatching { importLauncher.launch(arrayOf("*/*")) } }) { Text("导入文件") }
                        }
                    }
                } else {
                    items(entries, key = { it.id }) { entry ->
                        EntryRow(
                            entry,
                            onClick = { if (selectionMode) toggleSelection(entry.id) else onOpenEntry(entry.id) },
                            trailing = {
                                if (selectionMode) Checkbox(
                                    checked = entry.id in selectedIds,
                                    onCheckedChange = { toggleSelection(entry.id) },
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    if (pendingUris.isNotEmpty()) {
        ImportMetadataDialog(
            importKey = pendingUris,
            count = pendingUris.size,
            onDismiss = { pendingUris = emptyList() },
            onConfirm = { description, tags, category, sourceUrl, remark -> importPending(description, tags, category, sourceUrl, remark) },
        )
    }

    if (batchEditOpen) {
        BatchMetadataDialog(
            count = selectedIds.size,
            onDismiss = { batchEditOpen = false },
            onApply = { tags, category ->
                val ids = selectedIds.toList()
                batchEditOpen = false
                scope.launch {
                    var ok = 0
                    ids.forEach { id ->
                        val e = runCatching { Repository.get(id) }.getOrNull() ?: return@forEach
                        val mergedTags = if (tags.isBlank()) e.tags else listOf(e.tags, tags).filter { it.isNotBlank() }.joinToString(",")
                        val finalCategory = category.ifBlank { e.category }
                        if (Repository.updateMetadata(id, e.description, mergedTags, finalCategory)) ok++
                    }
                    Toast.makeText(context, "已更新 $ok 条", Toast.LENGTH_SHORT).show()
                    selectedIds = emptySet()
                    selectionMode = false
                }
            },
        )
    }

    if (deleteConfirmOpen) {
        AlertDialog(
            onDismissRequest = { deleteConfirmOpen = false },
            title = { Text("移入回收站？") },
            text = { Text("将把选中的 ${selectedIds.size} 条移入回收站，不会立刻删除原文件。") },
            confirmButton = {
                TextButton(onClick = {
                    val ids = selectedIds.toList()
                    deleteConfirmOpen = false
                    scope.launch {
                        ids.forEach { Repository.moveToTrash(it) }
                        Toast.makeText(context, "已移入回收站 ${ids.size} 条", Toast.LENGTH_SHORT).show()
                        selectedIds = emptySet()
                        selectionMode = false
                    }
                }) { Text("移入回收站") }
            },
            dismissButton = { TextButton(onClick = { deleteConfirmOpen = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun BatchMetadataDialog(
    count: Int,
    onDismiss: () -> Unit,
    onApply: (String, String) -> Unit,
) {
    var tags by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("批量编辑 $count 条") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = tags,
                    onValueChange = { tags = it },
                    label = { Text("追加标签，逗号分隔") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("分类路径，留空则不改") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("标签会追加到原有标签，不会覆盖；分类留空保持原值。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        },
        confirmButton = { TextButton(onClick = { onApply(tags, category) }) { Text("应用") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private fun hasAllFiles(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.R || runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
