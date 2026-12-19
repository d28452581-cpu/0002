package com.localhub.app.ui

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

@Composable
fun HomeScreen(
    onOpenEntry: (Long) -> Unit,
    onNewNote: () -> Unit,
    onOpenLibrary: (String?) -> Unit,
    onOpenSearch: () -> Unit,
    onRecord: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenTimeline: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenStatus: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by Repository.version.collectAsState()
    var recent by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var resurface by remember { mutableStateOf<Entry?>(null) }
    var pendingUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var importing by remember { mutableStateOf(false) }

    LaunchedEffect(version) {
        recent = runCatching { Repository.recent(8) }.getOrDefault(emptyList())
        resurface = runCatching { Repository.resurface() }.getOrNull()
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) pendingUris = uris
    }

    fun importPending(description: String, tags: String, category: String) {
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
                val result = Repository.importUri(uri, description = description, tags = tags, category = category)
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

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("本地仓", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(greeting(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f))
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "设置")
                }
            }
        }
        item {
            GlassCard(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                onClick = onOpenSearch,
                alpha = 0.9f,
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.size(10.dp))
                    Text("搜索笔记、文件、图片…", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickAction("新建笔记", Icons.Outlined.Add, Modifier.weight(1f)) { onNewNote() }
                QuickAction("导入", Icons.Outlined.UploadFile, Modifier.weight(1f)) {
                    runCatching { importLauncher.launch(arrayOf("*/*")) }
                }
                QuickAction("录音", Icons.Outlined.Mic, Modifier.weight(1f)) { onRecord() }
                QuickAction("存剪贴板", Icons.Outlined.ContentPaste, Modifier.weight(1f)) {
                    scope.launch {
                        val text = readClipboard(context)
                        if (text.isBlank()) Toast.makeText(context, "剪贴板里没有文字", Toast.LENGTH_SHORT).show()
                        else {
                            val id = Repository.addNote("剪贴板 ${formatDate(System.currentTimeMillis())}", text, "剪贴板", source = "剪贴板")
                            if (id > 0) Toast.makeText(context, "已存入笔记", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
        resurface?.let { entry ->
            item {
                SectionTitle("很久没见")
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), onClick = { onOpenEntry(entry.id) }) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(entryIcon(entry.type), contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(26.dp))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Spacer(Modifier.height(3.dp))
                            Text("上次访问 ${formatDate(entry.accessedAt)} · 共 ${entry.accessCount} 次", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
        item {
            SectionTitle("最近内容")
        }
        if (recent.isEmpty()) {
            item {
                EmptyState("还没有内容", "从导入一个文件或写一条笔记开始") 
            }
        } else {
            items(recent, key = { it.id }) { entry ->
                EntryRow(entry, onClick = { onOpenEntry(entry.id) })
            }
        }
        item {
            SectionTitle("全部能力")
        }
        item {
            val modules = listOf(
                ModuleItem("笔记", Icons.Outlined.Article) { onOpenLibrary(Entry.TYPE_NOTE) },
                ModuleItem("文件", Icons.Outlined.Folder) { onOpenLibrary("file") },
                ModuleItem("相册", Icons.Outlined.Image) { onOpenLibrary(Entry.TYPE_IMAGE) },
                ModuleItem("视频", Icons.Outlined.Movie) { onOpenLibrary(Entry.TYPE_VIDEO) },
                ModuleItem("音频", Icons.Outlined.Audiotrack) { onOpenLibrary(Entry.TYPE_AUDIO) },
                ModuleItem("文档", Icons.Outlined.Description) { onOpenLibrary(Entry.TYPE_DOCUMENT) },
                ModuleItem("提醒", Icons.Outlined.Notifications) { onOpenReminders() },
                ModuleItem("标签", Icons.Outlined.Label) { onOpenTags() },
                ModuleItem("时间线", Icons.Outlined.Timeline) { onOpenTimeline() },
                ModuleItem("回收站", Icons.Outlined.Delete) { onOpenTrash() },
                ModuleItem("状态", Icons.Outlined.BarChart) { onOpenStatus() },
            )
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                modules.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { item ->
                            GlassCard(Modifier.weight(1f), onClick = item.onClick) {
                                Column(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                    Spacer(Modifier.height(6.dp))
                                    Text(item.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }

    if (pendingUris.isNotEmpty()) {
        ImportMetadataDialog(
            importKey = pendingUris,
            count = pendingUris.size,
            onDismiss = { pendingUris = emptyList() },
            onConfirm = { description, tags, category -> importPending(description, tags, category) },
        )
    }
}

private data class ModuleItem(val label: String, val icon: ImageVector, val onClick: () -> Unit)

@Composable
private fun QuickAction(label: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    GlassCard(modifier, onClick = onClick, alpha = 0.82f) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(5.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

private fun greeting(): String {
    val cal = Calendar.getInstance()
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val part = when (hour) {
        in 5..10 -> "早上好"
        in 11..13 -> "中午好"
        in 14..17 -> "下午好"
        in 18..22 -> "晚上好"
        else -> "夜深了"
    }
    val week = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")[cal.get(Calendar.DAY_OF_WEEK) - 1]
    return String.format(Locale.getDefault(), "%s · %d月%d日 %s", part, cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH), week)
}

private fun readClipboard(context: Context): String = runCatching {
    val cm = context.getSystemService(ClipboardManager::class.java)
    val clip = cm.primaryClip ?: return ""
    if (clip.itemCount == 0) "" else clip.getItemAt(0).coerceToText(context).toString()
}.getOrDefault("")
