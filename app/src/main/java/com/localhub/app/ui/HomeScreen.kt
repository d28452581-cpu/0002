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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.localhub.app.data.Entry
import com.localhub.app.data.HubStatus
import com.localhub.app.data.Repository
import java.util.Calendar
import java.util.Locale

@Composable
fun HomeScreen(
    onOpenEntry: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTools: () -> Unit,
) {
    val version by Repository.version.collectAsState()
    var recent by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var resurface by remember { mutableStateOf<Entry?>(null) }
    var status by remember { mutableStateOf<HubStatus?>(null) }

    LaunchedEffect(version) {
        recent = runCatching { Repository.recent(10) }.getOrDefault(emptyList())
        resurface = runCatching { Repository.resurface() }.getOrNull()
        status = runCatching { Repository.status() }.getOrNull()
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("本地仓", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        greeting(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f),
                    )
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
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.size(10.dp))
                    Text(
                        "搜索笔记、文件、图片…",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
        status?.let { s ->
            item {
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), alpha = 0.82f) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp)) {
                        HomeMetric("全部", s.total, Modifier.weight(1f))
                        HomeMetric("图片", s.byType[Entry.TYPE_IMAGE] ?: 0, Modifier.weight(1f))
                        HomeMetric("文档", s.byType[Entry.TYPE_DOCUMENT] ?: 0, Modifier.weight(1f))
                        HomeMetric("笔记", (s.byType[Entry.TYPE_NOTE] ?: 0) + (s.byType[Entry.TYPE_MEMO] ?: 0), Modifier.weight(1f))
                    }
                }
            }
        }
        resurface?.let { entry ->
            item {
                SectionTitle("很久没见")
                GlassCard(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    onClick = { onOpenEntry(entry.id) },
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            entryIcon(entry.type),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(26.dp),
                        )
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "上次访问 ${formatDate(entry.accessedAt)} · 共 ${entry.accessCount} 次",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            )
                        }
                    }
                }
            }
        }
        item { SectionTitle("最近内容") }
        if (recent.isEmpty()) {
            item {
                EmptyState("还没有内容", "去功能页导入文件或写一条笔记。主界面会在这里展示最近预览。") {
                    TextButton(onClick = onOpenTools) { Text("打开功能") }
                }
            }
        } else {
            items(recent, key = { it.id }) { entry ->
                EntryRow(entry, onClick = { onOpenEntry(entry.id) })
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun HomeMetric(label: String, value: Int, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f))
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
