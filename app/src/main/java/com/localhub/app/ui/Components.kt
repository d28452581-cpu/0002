package com.localhub.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.localhub.app.core.AppLog
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import com.localhub.app.data.EntryTypes
import com.localhub.app.data.Taxonomy
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    alpha: Float = 0.86f,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val base = MaterialTheme.colorScheme.surface.copy(alpha = alpha)
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(base)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f), shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    ) { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {},
) {
    TopAppBar(
        title = { Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
        ),
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f),
        modifier = modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp),
    )
}

@Composable
fun EmptyState(title: String, hint: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
        Spacer(Modifier.height(14.dp))
        action()
    }
}

fun entryIcon(type: String, custom: String? = null): ImageVector = when (custom) {
    "folder" -> Icons.Outlined.Folder
    "image" -> Icons.Outlined.Image
    "movie" -> Icons.Outlined.Movie
    "document" -> Icons.Outlined.Description
    "audio" -> Icons.Outlined.Audiotrack
    "star" -> Icons.Outlined.Star
    else -> when (type) {
        Entry.TYPE_NOTE -> Icons.Outlined.Article
        Entry.TYPE_MEMO -> Icons.Outlined.Description
        Entry.TYPE_IMAGE -> Icons.Outlined.Image
        Entry.TYPE_VIDEO -> Icons.Outlined.Movie
        Entry.TYPE_AUDIO -> Icons.Outlined.Audiotrack
        Entry.TYPE_DOCUMENT -> Icons.Outlined.Description
        Entry.TYPE_LINK -> Icons.Outlined.Article
        Entry.TYPE_COLLECTION -> Icons.Outlined.Folder
        else -> Icons.Outlined.Folder
    }
}

@Composable
fun EntryRow(entry: Entry, onClick: () -> Unit, trailing: @Composable () -> Unit = {}) {
    GlassCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), onClick = onClick) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(entryIcon(entry.type, entry.iconKey), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (entry.favorite) {
                        Icon(Icons.Outlined.Star, contentDescription = "已收藏", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(15.dp))
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    buildString {
                        append(EntryTypes.label(entry.type))
                        if (entry.size > 0) append(" · ").append(formatBytes(entry.size))
                        append(" · ").append(formatDate(entry.updatedAt))
                        if (entry.categoryPath.isNotBlank()) append(" · ").append(Taxonomy.display(entry.categoryPath))
                        if (entry.description.isNotBlank()) append(" · ").append(entry.description.take(50).replace("\n", " "))
                        else if (entry.content.isNotBlank() && entry.isNote) append(" · ").append(entry.content.take(40).replace("\n", " "))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            trailing()
        }
    }
}

/** 统一预览入口：图片直接读取，视频按需抽首帧；失败时退回类型图标。 */
@Composable
fun EntryThumb(
    entry: Entry,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    showPlay: Boolean = false,
) {
    val context = LocalContext.current
    val initial = remember(entry.id, entry.filePath, entry.coverPath) {
        entry.coverPath?.let(::File)?.takeIf { it.exists() }
            ?: if (entry.type == Entry.TYPE_IMAGE) entry.filePath?.let(::File)?.takeIf { it.exists() } else null
    }
    val thumb by produceState<File?>(initialValue = initial, entry.id, entry.filePath, entry.coverPath) {
        if (value == null) {
            value = runCatching { Repository.thumbnail(entry) }.getOrNull()
        }
    }
    Box(
        modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val file = thumb
        if (file != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(file).crossfade(true).build(),
                contentDescription = entry.title,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                entryIcon(entry.type, entry.iconKey),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(34.dp),
            )
        }
        if (showPlay && entry.type == Entry.TYPE_VIDEO) {
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Movie, contentDescription = "视频", tint = Color.White, modifier = Modifier.size(27.dp))
            }
        }
    }
}

@Composable
fun TagChip(text: String, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
        modifier = if (onClick != null) Modifier.clickable { onClick() } else Modifier,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}


@Composable
fun ImportMetadataDialog(
    importKey: Any?,
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: (description: String, tags: String, category: String, sourceUrl: String, remark: String) -> Unit,
) {
    var description by remember(importKey) { mutableStateOf("") }
    var tags by remember(importKey) { mutableStateOf("") }
    var category by remember(importKey) { mutableStateOf("") }
    var sourceUrl by remember(importKey) { mutableStateOf("") }
    var remark by remember(importKey) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("入库信息") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "本次 $count 个文件共用这些信息，可以留空，入库后还能修改。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                )
                TextField(
                    value = description,
                    onValueChange = { description = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("一句话描述") },
                    placeholder = { Text("例如：上个月整理的项目资料") },
                    minLines = 2,
                    maxLines = 5,
                )
                TextField(
                    value = category,
                    onValueChange = { category = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("分类") },
                    placeholder = { Text("例如：工作/合同/2026") },
                    singleLine = true,
                )
                Text(
                    "分类和标签都可以用 / 分层；标签用逗号分隔多个。例如“项目/甲, 客户/华东”。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                )
                TextField(
                    value = tags,
                    onValueChange = { tags = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("标签") },
                    placeholder = { Text("例如：项目/合同, 客户/华东") },
                    singleLine = true,
                )
                TextField(
                    value = sourceUrl,
                    onValueChange = { sourceUrl = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("来源链接") },
                    placeholder = { Text("https://…") },
                    singleLine = true,
                )
                TextField(
                    value = remark,
                    onValueChange = { remark = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("备注") },
                    placeholder = { Text("作者、出处、补充说明等") },
                    minLines = 2,
                    maxLines = 4,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(description, tags, category, sourceUrl, remark) }) { Text("开始入库") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
fun SafeContent(tag: String, content: @Composable () -> Unit) {
    // Compose 不支持在组合调用外捕获异常；页面级异常由全局崩溃守卫落盘，
    // 数据层与各模块自身都用 runCatching 隔离。这里用 key 保证页面切换互不串扰。
    androidx.compose.runtime.key(tag) { content() }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var v = bytes.toDouble(); var i = 0
    while (v >= 1024 && i < units.size - 1) { v /= 1024; i++ }
    return String.format(Locale.getDefault(), if (i == 0) "%.0f %s" else "%.1f %s", v, units[i])
}

fun formatDate(ts: Long): String =
    runCatching { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(ts)) }.getOrDefault("")

fun formatFullDate(ts: Long): String =
    runCatching { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ts)) }.getOrDefault("")

fun formatDay(ts: Long): String =
    runCatching { SimpleDateFormat("yyyy年M月d日", Locale.getDefault()).format(Date(ts)) }.getOrDefault("")

@Composable
fun Dot(color: Color, size: Int = 8) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(color))
}
