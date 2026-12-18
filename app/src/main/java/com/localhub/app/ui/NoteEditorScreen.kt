package com.localhub.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.localhub.app.core.AppLog
import com.localhub.app.data.NoteVersion
import com.localhub.app.data.Repository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NoteEditorScreen(entryId: Long?, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var currentId by remember { mutableStateOf(entryId) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(entryId == null) }
    var dirty by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var savedAt by remember { mutableStateOf<Long?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var versions by remember { mutableStateOf<List<NoteVersion>>(emptyList()) }

    LaunchedEffect(entryId) {
        if (entryId != null) {
            runCatching { Repository.get(entryId) }.getOrNull()?.let { e ->
                title = e.title; content = e.content; tags = e.tags
            }
            loaded = true
        }
    }

    suspend fun saveNow(): Long? {
        if (!loaded) return currentId
        if (title.isBlank() && content.isBlank()) return currentId
        saving = true
        val id = currentId
        val result = if (id == null) {
            val newId = Repository.addNote(title, content, tags, source = "手写")
            if (newId > 0) { currentId = newId; newId } else null
        } else {
            if (Repository.saveNote(id, title, content, tags)) id else null
        }
        saving = false
        if (result != null) {
            dirty = false
            savedAt = System.currentTimeMillis()
        }
        return result
    }

    fun exit() {
        scope.launch {
            runCatching { saveNow() }
            onBack()
        }
    }

    BackHandler { exit() }

    LaunchedEffect(title, content, tags, dirty) {
        if (dirty && loaded) {
            delay(900)
            runCatching { saveNow() }
        }
    }

    LaunchedEffect(showHistory) {
        if (showHistory && currentId != null) {
            versions = runCatching { Repository.versions(currentId!!) }.getOrDefault(emptyList())
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenHeader(
            if (currentId == null) "新建笔记" else "编辑笔记",
            onBack = { exit() },
            actions = {
                if (currentId != null) IconButton(onClick = { showHistory = true }) {
                    Icon(Icons.Outlined.History, contentDescription = "历史版本")
                }
            },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(
                when {
                    saving -> "保存中…"
                    dirty -> "编辑中，稍后自动保存"
                    savedAt != null -> "已保存 ${formatDate(savedAt!!)}"
                    else -> "自动保存开启"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
            )
        }
        TextField(
            value = title,
            onValueChange = { title = it; dirty = true },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            placeholder = { Text("标题", style = MaterialTheme.typography.titleLarge) },
            textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        TextField(
            value = tags,
            onValueChange = { tags = it; dirty = true },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            placeholder = { Text("标签，用逗号分隔", style = MaterialTheme.typography.bodyMedium) },
            textStyle = MaterialTheme.typography.bodyMedium,
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        Spacer(Modifier.height(4.dp))
        TextField(
            value = content,
            onValueChange = { content = it; dirty = true },
            modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp),
            placeholder = { Text("写点什么…") },
            textStyle = MaterialTheme.typography.bodyLarge,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
        )
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text("历史版本") },
            text = {
                if (versions.isEmpty()) Text("还没有历史版本。每次保存旧内容会留在这里，最多 50 份。")
                else LazyColumn(Modifier.height(300.dp)) {
                    items(versions, key = { it.id }) { v ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(formatFullDate(v.savedAt), style = MaterialTheme.typography.labelSmall)
                            Text(v.content.take(120).ifBlank { "（空）" }, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                            TextButton(onClick = {
                                content = v.content; dirty = true; showHistory = false
                                AppLog.i("Editor", "恢复历史版本 ${v.id}")
                            }) { Text("恢复此版本") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHistory = false }) { Text("关闭") } },
        )
    }
}
