package com.localhub.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import com.localhub.app.data.SearchResult
import com.localhub.app.data.Taxonomy
import kotlinx.coroutines.delay

@Composable
fun SearchScreen(
    onOpenEntry: (Long) -> Unit,
    onBack: (() -> Unit)? = null,
    initialQuery: String = "",
    initialTag: String? = null,
) {
    var query by remember { mutableStateOf(initialQuery) }
    var type by remember { mutableStateOf<String?>(null) }
    var tag by remember { mutableStateOf(initialTag) }
    var result by remember { mutableStateOf<SearchResult?>(null) }
    var tags by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    val version by Repository.version.collectAsState()

    LaunchedEffect(version) { tags = runCatching { Repository.allTags() }.getOrDefault(emptyList()) }
    LaunchedEffect(query, type, tag, version) {
        if (query.isBlank()) {
            result = tag?.let { Repository.byTag(it, type) }
            return@LaunchedEffect
        }
        delay(240)
        result = Repository.search(query, type, tag)
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("搜索", onBack = onBack)
        GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp), alpha = 0.9f) {
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("搜索全部内容") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                        Icon(Icons.Outlined.Close, contentDescription = "清空")
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {}),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(null to "全部", Entry.TYPE_IMAGE to "图片", Entry.TYPE_VIDEO to "视频",
                Entry.TYPE_AUDIO to "音频", Entry.TYPE_DOCUMENT to "文档", Entry.TYPE_NOTE to "笔记",
                Entry.TYPE_FILE to "文件").forEach { (t, label) ->
                TagChip(label, selected = type == t) { type = t }
            }
        }
        if (tags.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tags.take(20).forEach { (name, count) ->
                    TagChip("#${Taxonomy.display(name)} $count", selected = tag == name) {
                        tag = if (tag == name) null else name
                    }
                }
            }
        }
        result?.let { r ->
            Text(
                if (r.indexedCount < r.totalCount) "找到 ${r.items.size} 条；全库 ${r.totalCount} 条，其中 ${r.indexedCount} 条已索引"
                else "找到 ${r.items.size} 条；全库 ${r.totalCount} 条均已索引",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.62f),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }
        LazyColumn(Modifier.weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 20.dp)) {
            val r = result
            if (query.isBlank() && tag == null) {
                item {
                    EmptyState("搜点什么", "支持中文按字搜索，可叠加类型与标签过滤")
                }
            } else if (r == null) {
                item { Text("正在搜索…", Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium) }
            } else if (r.items.isEmpty()) {
                item { EmptyState("没有结果", "换个词，或检查内容是否已经导入") }
            } else {
                items(r.items, key = { it.id }) { entry -> EntryRow(entry, onClick = { onOpenEntry(entry.id) }) }
            }
        }
    }
}
