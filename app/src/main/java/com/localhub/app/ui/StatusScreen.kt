package com.localhub.app.ui

import android.widget.Toast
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.localhub.app.core.Capabilities
import com.localhub.app.core.ExtensionRegistry
import com.localhub.app.data.HubStatus
import com.localhub.app.data.Repository
import kotlinx.coroutines.launch

@Composable
fun StatusScreen(onBack: () -> Unit, onOpenCapabilities: () -> Unit, onOpenLogs: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by Repository.version.collectAsState()
    var status by remember { mutableStateOf<HubStatus?>(null) }
    LaunchedEffect(version) { status = runCatching { Repository.status() }.getOrNull() }
    val caps = Capabilities.counts()
    val modules = ExtensionRegistry.modules()

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("状态", onBack = onBack, actions = {
            IconButton(onClick = { scope.launch { status = runCatching { Repository.status() }.getOrNull() } }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "刷新")
            }
        })
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 30.dp)) {
            item {
                status?.let { s ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatCard("条目", s.total.toString(), Modifier.weight(1f))
                        StatCard("已索引", s.indexed.toString(), Modifier.weight(1f))
                        StatCard("回收站", s.trash.toString(), Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatCard("数据库", formatBytes(s.dbBytes), Modifier.weight(1f))
                        StatCard("已用存储", formatBytes(s.storageBytes), Modifier.weight(1f))
                        StatCard("剩余空间", formatBytes(s.freeBytes), Modifier.weight(1f))
                    }
                    GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            InfoRow("搜索索引", if (s.ftsAvailable) "FTS5 正常" else "FTS5 不可用，正在用 LIKE 兜底")
                            InfoRow("存储位置", if (s.publicMode) "公共目录 LocalHub" else "应用私有目录")
                            InfoRow("索引缺口", if (s.total > s.indexed) "${s.total - s.indexed} 条尚未索引" else "无")
                        }
                    }
                } ?: Text("正在统计…", Modifier.padding(20.dp))
            }
            item {
                SectionTitle("维护")
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        scope.launch {
                            val n = Repository.rebuildIndex()
                            Toast.makeText(context, "索引已重建：$n 条", Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("重建搜索索引") }
                    TextButton(onClick = onOpenCapabilities) { Text("能力清单") }
                    TextButton(onClick = onOpenLogs) { Text("日志") }
                }
            }
            item { SectionTitle("模块状态") }
            items(modules, key = { it.id }) { m ->
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(m.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text(m.status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    }
                }
            }
            item {
                SectionTitle("能力概览")
                Text("已实现 ${caps.first} 项 · 部分/预留 ${caps.second} 项 · 本版不做 ${caps.third} 项",
                    Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f))
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    GlassCard(modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(0.3f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
        Text(value, Modifier.weight(0.7f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun CapabilitiesScreen(onBack: () -> Unit) {
    var filter by remember { mutableStateOf<String?>(null) }
    val items = Capabilities.list.filter { filter == null || it.status == filter }
    val counts = Capabilities.counts()
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("能力清单", onBack = onBack)
        Text("按选定清单如实标注：已实现、部分、预留接口、本版不做。共 ${Capabilities.list.size} 项，已实现 ${counts.first} 项。",
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f))
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TagChip("全部", filter == null) { filter = null }
            TagChip("已实现", filter == "READY") { filter = "READY" }
            TagChip("部分", filter == "PARTIAL") { filter = "PARTIAL" }
            TagChip("预留", filter == "SLOT") { filter = "SLOT" }
            TagChip("不做", filter == "OFF") { filter = "OFF" }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(items, key = { it.id }) { c ->
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)) {
                    Row(Modifier.padding(14.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("${c.id}  ${c.name}", style = MaterialTheme.typography.titleMedium)
                            if (c.detail.isNotBlank()) Text(c.detail, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        Text(statusLabel(c.status), style = MaterialTheme.typography.labelSmall,
                            color = statusColor(c.status), modifier = Modifier.padding(start = 10.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun statusColor(status: String) = when (status) {
    "READY" -> MaterialTheme.colorScheme.primary
    "PARTIAL" -> MaterialTheme.colorScheme.secondary
    "SLOT" -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    else -> MaterialTheme.colorScheme.error
}

private fun statusLabel(status: String) = when (status) {
    "READY" -> "已实现"
    "PARTIAL" -> "部分"
    "SLOT" -> "预留"
    else -> "不做"
}
