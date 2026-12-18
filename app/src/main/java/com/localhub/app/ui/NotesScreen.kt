package com.localhub.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository

@Composable
fun NotesScreen(onOpenEntry: (Long) -> Unit, onNewNote: () -> Unit, onBack: (() -> Unit)? = null) {
    val version by Repository.version.collectAsState()
    var notes by remember { mutableStateOf<List<Entry>>(emptyList()) }
    LaunchedEffect(version) {
        val a = runCatching { Repository.list(Entry.TYPE_NOTE) }.getOrDefault(emptyList())
        val b = runCatching { Repository.list(Entry.TYPE_MEMO) }.getOrDefault(emptyList())
        notes = (a + b).sortedByDescending { it.updatedAt }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("笔记与备忘录", onBack = onBack, actions = {
                IconButton(onClick = onNewNote) { Icon(Icons.Outlined.Add, contentDescription = "新建") }
            })
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 90.dp)) {
                if (notes.isEmpty()) {
                    item { EmptyState("还没有笔记", "写一条，或把分享的文字存进来") }
                } else {
                    items(notes, key = { it.id }) { entry -> EntryRow(entry, onClick = { onOpenEntry(entry.id) }) }
                }
            }
        }
        FloatingActionButton(
            onClick = onNewNote,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) { Icon(Icons.Outlined.Add, contentDescription = "新建笔记") }
    }
}
