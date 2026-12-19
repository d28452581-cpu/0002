package com.localhub.app.ui

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun ToolsScreen(
    onNewNote: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenLibrary: (String?) -> Unit,
    onRecord: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenTimeline: () -> Unit,
    onOpenCollections: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenStatus: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var importing by remember { mutableStateOf(false) }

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

    fun saveClipboard() {
        scope.launch {
            val text = readClipboard(context)
            if (text.isBlank()) {
                Toast.makeText(context, "剪贴板里没有文字", Toast.LENGTH_SHORT).show()
            } else {
                val id = Repository.addNote(
                    "剪贴板 ${formatDate(System.currentTimeMillis())}",
                    text,
                    "剪贴板",
                    source = "剪贴板",
                )
                Toast.makeText(context, if (id > 0) "已存入笔记" else "保存失败", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val sections = listOf(
        ToolSection(
            "创建",
            listOf(
                ToolAction("新建笔记", "写点东西", Icons.Outlined.Add, onNewNote),
                ToolAction("导入文件", "入库时可补全信息", Icons.Outlined.UploadFile) {
                    runCatching { importLauncher.launch(arrayOf("*/*")) }
                        .onFailure { Toast.makeText(context, "无法打开文件选择器", Toast.LENGTH_SHORT).show() }
                },
                ToolAction("录音", "直接收录", Icons.Outlined.Mic, onRecord),
                ToolAction("存剪贴板", "保存当前文字", Icons.Outlined.ContentPaste, ::saveClipboard),
            ),
        ),
        ToolSection(
            "内容",
            listOf(
                ToolAction("笔记与备忘", "查看全部笔记", Icons.Outlined.Article, onOpenNotes),
                ToolAction("文件", "普通文件", Icons.Outlined.Folder) { onOpenLibrary("file") },
                ToolAction("相册", "图片网格", Icons.Outlined.Image) { onOpenLibrary(Entry.TYPE_IMAGE) },
                ToolAction("视频", "本地视频", Icons.Outlined.Movie) { onOpenLibrary(Entry.TYPE_VIDEO) },
                ToolAction("音频", "本地音频", Icons.Outlined.Audiotrack) { onOpenLibrary(Entry.TYPE_AUDIO) },
                ToolAction("文档", "PDF 与办公文档", Icons.Outlined.Description) { onOpenLibrary(Entry.TYPE_DOCUMENT) },
            ),
        ),
        ToolSection(
            "整理",
            listOf(
                ToolAction("分类", "无限层级目录", Icons.Outlined.Folder, onOpenCategories),
                ToolAction("标签", "可分层标签", Icons.Outlined.Label, onOpenTags),
                ToolAction("时间线", "按时间回看", Icons.Outlined.Timeline, onOpenTimeline),
                ToolAction("合集", "把一组内容放在一起", Icons.Outlined.Folder, onOpenCollections),
                ToolAction("提醒", "到点通知", Icons.Outlined.Notifications, onOpenReminders),
                ToolAction("回收站", "恢复或清理", Icons.Outlined.Delete, onOpenTrash),
            ),
        ),
        ToolSection(
            "系统",
            listOf(
                ToolAction("状态与索引", "存储和能力状态", Icons.Outlined.BarChart, onOpenStatus),
            ),
        ),
    )

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            ScreenHeader("功能")
            Text(
                "创建、浏览、整理和系统工具都在这里；首页只保留内容预览。",
                Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            )
        }
        if (importing) {
            item {
                Row(
                    Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.padding(end = 10.dp).size(18.dp), strokeWidth = 2.dp)
                    Text("正在入库，请稍等…", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        sections.forEach { section ->
            item(key = "section-${section.title}") { SectionTitle(section.title) }
            section.actions.chunked(2).forEachIndexed { index, row ->
                item(key = "section-${section.title}-$index") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { action ->
                            ToolTile(action, Modifier.weight(1f))
                        }
                        repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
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
}

private data class ToolSection(val title: String, val actions: List<ToolAction>)

private data class ToolAction(
    val label: String,
    val hint: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
private fun ToolTile(action: ToolAction, modifier: Modifier = Modifier) {
    GlassCard(modifier, onClick = action.onClick, alpha = 0.84f) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(action.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(action.label, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(
                    action.hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    maxLines = 1,
                )
            }
        }
    }
}

private fun readClipboard(context: Context): String = runCatching {
    val cm = context.getSystemService(ClipboardManager::class.java)
    val clip = cm.primaryClip ?: return ""
    if (clip.itemCount == 0) "" else clip.getItemAt(0).coerceToText(context).toString()
}.getOrDefault("")
