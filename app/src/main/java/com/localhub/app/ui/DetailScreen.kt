package com.localhub.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.localhub.app.core.AppLog
import com.localhub.app.core.PrivacyManager
import com.localhub.app.core.Reminders
import com.localhub.app.data.Entry
import com.localhub.app.data.EntryTypes
import com.localhub.app.data.Repository
import com.localhub.app.data.Taxonomy
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

@Composable
fun DetailScreen(
    entryId: Long,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onEditInfo: (Long) -> Unit,
    onPlay: (Long) -> Unit,
    onViewImage: (Long) -> Unit,
    onOpenEntry: (Long) -> Unit,
    onRead: (Long) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by Repository.version.collectAsState()
    var entry by remember { mutableStateOf<Entry?>(null) }
    var showDelete by remember { mutableStateOf(false) }
    var showReminder by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<Entry?>(null) }
    var collectionMembers by remember { mutableStateOf<List<Entry>>(emptyList()) }

    LaunchedEffect(entryId, version) {
        val loaded = runCatching { Repository.get(entryId) }.getOrNull()
        entry = loaded
        collectionMembers = if (loaded?.isCollection == true) {
            runCatching { Repository.collectionItems(loaded) }.getOrDefault(emptyList())
        } else emptyList()
        runCatching { Repository.recordAccess(entryId) }
    }

    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(
        entry?.mime ?: if (entry?.isNote == true) "text/markdown" else "application/octet-stream"
    )) { uri ->
        val e = pendingExport
        if (uri != null && e != null) scope.launch {
            val ok = if (e.isNote) Repository.exportNote(e, uri)
            else e.filePath?.let { Repository.exportFile(File(it), uri) } ?: false
            Toast.makeText(context, if (ok) "已导出" else "导出失败", Toast.LENGTH_SHORT).show()
        }
    }

    val e = entry
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = e?.title ?: "详情",
            onBack = onBack,
            actions = {
                if (e != null) IconButton(onClick = { scope.launch { Repository.toggleFavorite(e.id) } }) {
                    Icon(if (e.favorite) Icons.Outlined.Star else Icons.Outlined.StarBorder, contentDescription = "收藏")
                }
                if (e != null && !e.isPrivate) IconButton(onClick = { showDelete = true }) {
                    Icon(Icons.Outlined.Delete, contentDescription = "删除")
                }
            },
        )
        if (e == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("条目不存在或已被删除") }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 30.dp)) {
                item { HeroPreview(e, onPlay = { onPlay(e.id) }, onViewImage = { onViewImage(e.id) }) }
                item {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (e.isNote) ActionTile("编辑", Icons.Outlined.Edit) { onEdit(e.id) }
                        if (e.content.isNotBlank() && (e.isNote || e.type == Entry.TYPE_DOCUMENT))
                            ActionTile("阅读", Icons.Outlined.Article) { onRead(e.id) }
                        if (!e.isNote && (e.type == Entry.TYPE_VIDEO || e.type == Entry.TYPE_AUDIO))
                            ActionTile("播放", Icons.Outlined.PlayArrow) { onPlay(e.id) }
                        if (e.type != Entry.TYPE_VIDEO && e.type != Entry.TYPE_AUDIO && !e.isNote)
                            ActionTile("打开", Icons.Outlined.PlayArrow) { openExternally(context, e) }
                        ActionTile("分享", Icons.Outlined.Share) { shareEntry(context, e) }
                        ActionTile("导出", Icons.Outlined.Download) {
                            if (e.filePath != null || e.isNote) {
                                pendingExport = e
                                val name = if (e.isNote) e.title.replace(Regex("[\\\\/:*?\"<>|]"), "_") + ".md" else e.title
                                runCatching { createDoc.launch(name) }.onFailure {
                                    Toast.makeText(context, "无法打开导出选择器", Toast.LENGTH_SHORT).show()
                                }
                            } else Toast.makeText(context, "这条没有可导出的文件", Toast.LENGTH_SHORT).show()
                        }
                        ActionTile("信息", Icons.Outlined.Label) { onEditInfo(e.id) }
                        if (e.sourceUrl.isNotBlank()) {
                            ActionTile("链接", Icons.Outlined.Link) { openSourceUrl(context, e.sourceUrl) }
                        }
                        if (!e.isPrivate) {
                            ActionTile("提醒", Icons.Outlined.Notifications) { showReminder = true }
                        }
                        ActionTile(if (e.isPrivate) "移出隐私" else "移入隐私", Icons.Outlined.Shield) {
                            if (!e.isPrivate && !PrivacyManager.hasPin()) {
                                Toast.makeText(context, "请先在设置 > 隐私空间设置 PIN", Toast.LENGTH_SHORT).show()
                            } else scope.launch {
                                if (!e.isPrivate) Reminders.cancel(context, e.id)
                                val ok = Repository.setPrivate(e.id, !e.isPrivate)
                                Toast.makeText(
                                    context,
                                    if (ok) {
                                        if (e.isPrivate) "已移出隐私空间" else "已移入隐私空间"
                                    } else "操作失败，请查看日志",
                                    Toast.LENGTH_SHORT,
                                ).show()
                                if (ok) onBack()
                            }
                        }
                        if (!e.isPrivate) {
                            ActionTile("删除", Icons.Outlined.Delete) { showDelete = true }
                        }
                    }
                }
                if (e.isCollection) {
                    item {
                        SectionTitle("合集成员 · ${collectionMembers.size}", Modifier.padding(horizontal = 18.dp))
                        if (collectionMembers.isEmpty()) {
                            EmptyState("合集还是空的", "删除成员或内容被清理后会显示在这里")
                        } else {
                            Column {
                                collectionMembers.forEach { member ->
                                    EntryRow(member, onClick = { onOpenEntry(member.id) })
                                }
                            }
                        }
                    }
                }
                item {
                    GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            MetaRow("类型", EntryTypes.label(e.type))
                            MetaRow("来源", e.source.ifBlank { "未知" })
                            MetaRow("创建", formatFullDate(e.createdAt))
                            MetaRow("添加", formatFullDate(e.effectiveAddedAt))
                            MetaRow("入库", formatFullDate(e.effectiveStoredAt))
                            MetaRow("修改", formatFullDate(e.updatedAt))
                            MetaRow("访问", "${formatFullDate(e.accessedAt)} · ${e.accessCount} 次")
                            if (e.size > 0) MetaRow("大小", formatBytes(e.size))
                            if (!e.hash.isNullOrBlank()) MetaRow("哈希", e.hash.take(16) + "…")
                            if (!e.mime.isNullOrBlank()) MetaRow("格式", e.mime!!)
                            if (!e.filePath.isNullOrBlank()) MetaRow("路径", e.filePath!!)
                            if (e.reminderAt != null) MetaRow("提醒", formatFullDate(e.reminderAt!!))
                            if (e.isPrivate) MetaRow("隐私", "仅隐私空间可见")
                            if (e.categoryPath.isNotBlank()) MetaRow("分类", Taxonomy.display(e.categoryPath))
                            if (e.tagList.isNotEmpty()) MetaRow("标签", e.tagList.map { Taxonomy.display(it) }.joinToString(" · "))
                            if (e.description.isNotBlank()) MetaRow("描述", e.description)
                            if (e.sourceUrl.isNotBlank()) MetaRow("链接", e.sourceUrl)
                            if (e.remark.isNotBlank()) MetaRow("备注", e.remark)
                            e.customFields.forEach { (key, value) ->
                                if (key.isNotBlank() || value.isNotBlank()) MetaRow(key.ifBlank { "信息" }, value)
                            }
                        }
                    }
                }
                if (e.isNote && e.content.isNotBlank()) {
                    item {
                        GlassCard(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text(e.content, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                if (!e.isNote && !e.filePath.isNullOrBlank() && !File(e.filePath!!).exists()) {
                    item {
                        GlassCard(Modifier.fillMaxWidth().padding(16.dp)) {
                            Text("原文件已不存在，可能被外部移动或删除了。条目仍保留，可删除它或重新导入。",
                                Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }

    if (showDelete && e != null) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("移到回收站？") },
            text = { Text("文件与内容会保留，可从回收站恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    showDelete = false
                    scope.launch { Repository.moveToTrash(e.id); onBack() }
                }) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { showDelete = false }) { Text("取消") } },
        )
    }

    if (showReminder && e != null) {
        AlertDialog(
            onDismissRequest = { showReminder = false },
            title = { Text("提醒") },
            text = {
                Text(if (e.reminderAt != null) "当前提醒：${formatFullDate(e.reminderAt!!)}" else "给这条内容设置一个到点提醒。")
            },
            confirmButton = {
                TextButton(onClick = {
                    showReminder = false
                    pickDateTime(context) { at ->
                        if (at <= System.currentTimeMillis()) {
                            Toast.makeText(context, "时间已过，请重新选择", Toast.LENGTH_SHORT).show()
                        } else {
                            scope.launch {
                                if (Repository.setReminder(e.id, at)) {
                                    Reminders.schedule(context, e.copy(reminderAt = at))
                                    Toast.makeText(context, "已设置提醒", Toast.LENGTH_SHORT).show()
                                } else Toast.makeText(context, "设置失败", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }) { Text("设置时间") }
            },
            dismissButton = {
                Row {
                    if (e.reminderAt != null) TextButton(onClick = {
                        showReminder = false
                        scope.launch {
                            Repository.setReminder(e.id, null)
                            Reminders.cancel(context, e.id)
                            Toast.makeText(context, "提醒已取消", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("取消提醒") }
                    TextButton(onClick = { showReminder = false }) { Text("关闭") }
                }
            },
        )
    }
}

@Composable
private fun HeroPreview(e: Entry, onPlay: () -> Unit, onViewImage: () -> Unit) {
    val context = LocalContext.current
    when {
        e.type == Entry.TYPE_IMAGE && e.filePath != null -> {
            Box(
                Modifier.fillMaxWidth().height(260.dp).padding(16.dp).clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant).clickable { onViewImage() },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(File(e.filePath)).crossfade(true).build(),
                    contentDescription = e.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        e.type == Entry.TYPE_VIDEO -> {
            GlassCard(Modifier.fillMaxWidth().padding(16.dp), onClick = onPlay) {
                Column {
                    Box(Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(18.dp))) {
                        EntryThumb(e, Modifier.fillMaxSize(), showPlay = true)
                    }
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = "播放", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                        Column(Modifier.padding(start = 8.dp)) {
                            Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text("视频 · 点击播放", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
        e.type == Entry.TYPE_AUDIO -> {
            GlassCard(Modifier.fillMaxWidth().padding(16.dp), onClick = onPlay) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.PlayArrow, contentDescription = "播放", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                    }
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text("音频 · 点击播放", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                }
            }
        }
        e.isNote -> {
            GlassCard(Modifier.fillMaxWidth().padding(16.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(e.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(e.content.take(240).ifBlank { "空笔记" }, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        e.coverPath != null -> {
            GlassCard(Modifier.fillMaxWidth().padding(16.dp)) {
                Column {
                    Box(Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(18.dp))) {
                        EntryThumb(e, Modifier.fillMaxSize())
                    }
                    Text(
                        e.title,
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        else -> {
            GlassCard(Modifier.fillMaxWidth().padding(16.dp)) {
                Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(entryIcon(e.type, e.iconKey), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(EntryTypes.label(e.type), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
            }
        }
    }
}

@Composable
private fun ActionTile(label: String, icon: ImageVector, onClick: () -> Unit) {
    GlassCard(Modifier.size(width = 78.dp, height = 70.dp), onClick = onClick, alpha = 0.82f) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
            Spacer(Modifier.height(5.dp))
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.size(width = 54.dp, height = 20.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

private fun pickDateTime(context: android.content.Context, onPicked: (Long) -> Unit) {
    val now = Calendar.getInstance()
    val dateDialog = DatePickerDialog(context, { _, y, m, d ->
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, y); set(Calendar.MONTH, m); set(Calendar.DAY_OF_MONTH, d)
            set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
        }
        TimePickerDialog(context, { _, h, min ->
            cal.set(Calendar.HOUR_OF_DAY, h); cal.set(Calendar.MINUTE, min)
            onPicked(cal.timeInMillis)
        }, 9, 0, true).show()
    }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))
    dateDialog.show()
}

private fun shareEntry(context: android.content.Context, e: Entry) {
    runCatching {
        if (e.isNote) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, e.title)
                putExtra(Intent.EXTRA_TEXT, e.content)
            }
            context.startActivity(Intent.createChooser(intent, "分享笔记"))
        } else {
            val file = e.filePath?.let { File(it) } ?: error("没有文件")
            if (!file.exists()) error("文件不存在")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = e.mime ?: "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "分享文件"))
        }
    }.onFailure {
        AppLog.w("Detail", "分享失败", it)
        Toast.makeText(context, "分享失败：${it.message}", Toast.LENGTH_SHORT).show()
    }
}

private fun openExternally(context: android.content.Context, e: Entry) {
    runCatching {
        val file = e.filePath?.let { File(it) } ?: error("这条内容没有文件")
        if (!file.exists()) error("文件不存在")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, e.mime ?: "application/octet-stream")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "用其他应用打开"))
    }.onFailure {
        Toast.makeText(context, "没有找到能打开它的应用", Toast.LENGTH_SHORT).show()
    }
}

private fun openSourceUrl(context: android.content.Context, value: String) {
    runCatching {
        val url = if (value.contains("://")) value else "https://$value"
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, "无法打开来源链接", Toast.LENGTH_SHORT).show()
    }
}
