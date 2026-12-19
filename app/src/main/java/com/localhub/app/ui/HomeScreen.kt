package com.localhub.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewList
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import com.localhub.app.data.Taxonomy

private enum class HomeViewMode { CARDS, LIST }

@Composable
fun HomeScreen(
    onOpenEntry: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTools: () -> Unit,
) {
    val version by Repository.version.collectAsState()
    var recent by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var viewMode by remember { mutableStateOf(HomeViewMode.CARDS) }

    LaunchedEffect(version) {
        recent = runCatching { Repository.recent(60) }.getOrDefault(emptyList())
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GlassCard(
                    Modifier.weight(1f).height(44.dp),
                    onClick = onOpenSearch,
                    alpha = 0.92f,
                ) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "搜索内容",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                IconButton(onClick = {
                    viewMode = if (viewMode == HomeViewMode.CARDS) HomeViewMode.LIST else HomeViewMode.CARDS
                }) {
                    Icon(
                        if (viewMode == HomeViewMode.CARDS) Icons.Outlined.ViewList else Icons.Outlined.GridView,
                        contentDescription = if (viewMode == HomeViewMode.CARDS) "切换列表视图" else "切换卡片视图",
                    )
                }
            }
        }

        if (recent.isEmpty()) {
            item {
                EmptyState("还没有内容", "去功能页导入文件或写一条笔记，预览会出现在这里。") {
                    TextButton(onClick = onOpenTools) { Text("打开功能") }
                }
            }
        } else {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("最近内容", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f), modifier = Modifier.weight(1f))
                    Text("${recent.size} 条", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.48f))
                }
            }
            if (viewMode == HomeViewMode.LIST) {
                items(recent, key = { it.id }) { entry ->
                    EntryRow(entry, onClick = { onOpenEntry(entry.id) })
                }
            } else {
                items(recent.chunked(2), key = { it.firstOrNull()?.id ?: 0L }) { row ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        row.forEach { entry ->
                            HomePreviewCard(entry, Modifier.weight(1f)) { onOpenEntry(entry.id) }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun HomePreviewCard(entry: Entry, modifier: Modifier = Modifier, onClick: () -> Unit) {
    GlassCard(modifier, onClick = onClick, alpha = 0.9f) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1.08f).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))) {
                EntryThumb(entry, Modifier.fillMaxSize(), showPlay = true)
            }
            Column(Modifier.padding(horizontal = 11.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val summary = entry.description.ifBlank { entry.remark }.trim()
                if (summary.isNotEmpty()) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val custom = entry.customFields.firstOrNull { it.second.isNotBlank() }
                if (custom != null) {
                    Text(
                        "${custom.first.ifBlank { "信息" }}：${custom.second}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (entry.sourceUrl.isNotBlank()) {
                    Text(
                        entry.sourceUrl,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    buildString {
                        append(com.localhub.app.data.EntryTypes.label(entry.type))
                        if (entry.categoryPath.isNotBlank()) append(" · ").append(Taxonomy.display(entry.categoryPath))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
