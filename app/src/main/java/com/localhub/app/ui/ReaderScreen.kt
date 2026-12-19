package com.localhub.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import java.io.File

/** 阅读页与文件打开分开：正文可在这里调字号、看长文；原文件仍可交给其他应用。 */
@Composable
fun ReaderScreen(entryId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    var entry by remember { mutableStateOf<Entry?>(null) }
    var fontSize by remember { mutableStateOf(17f) }
    var showMore by remember { mutableStateOf(false) }
    LaunchedEffect(entryId) {
        entry = runCatching { Repository.get(entryId) }.getOrNull()
    }
    val e = entry
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = e?.title ?: "阅读",
            onBack = onBack,
            actions = {
                if (e != null && e.content.isNotBlank()) {
                    IconButton(onClick = { fontSize = (fontSize - 1f).coerceAtLeast(13f) }) {
                        Icon(Icons.Outlined.Remove, contentDescription = "缩小字号")
                    }
                    IconButton(onClick = { fontSize = (fontSize + 1f).coerceAtMost(26f) }) {
                        Icon(Icons.Outlined.Add, contentDescription = "放大字号")
                    }
                }
            },
        )
        if (e == null) {
            EmptyState("条目不存在", "它可能已经被删除")
        } else {
            val body = e.content.trim()
            if (body.isBlank()) {
                EmptyState(
                    "没有可阅读的正文",
                    if (e.isNote) "这条笔记还没有内容" else "文档没有文本层；扫描件需要 OCR，当前不会伪装成已识别",
                ) {
                    TextButton(onClick = { showMore = !showMore }) { Text(if (showMore) "收起文件信息" else "查看文件信息") }
                }
                if (showMore) {
                    Text(
                        buildString {
                            append("文件：").append(e.filePath?.let { File(it).name } ?: "无")
                            append("\n格式：").append(e.mime ?: "未知")
                            append("\n大小：").append(formatBytes(e.size))
                        },
                        Modifier.padding(horizontal = 24.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.68f),
                    )
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 44.dp),
                ) {
                    item {
                        val paragraphs = body.split(Regex("\\n\\s*\\n|\\r\\n\\s*\\r\\n"))
                            .map { it.trim() }.filter { it.isNotEmpty() }
                        if (paragraphs.size <= 1) {
                            Text(
                                body,
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSize.sp, lineHeight = (fontSize * 1.7f).sp),
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                paragraphs.forEach { paragraph ->
                                    Text(
                                        paragraph,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = fontSize.sp, lineHeight = (fontSize * 1.7f).sp),
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Spacer(Modifier.height(24.dp))
                        Text(
                            "正文来自导入时的文本抽取；原文件不会在这里被改写。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f),
                        )
                    }
                }
            }
        }
    }
}
