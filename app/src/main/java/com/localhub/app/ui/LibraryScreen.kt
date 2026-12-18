package com.localhub.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun LibraryScreen(
    initialType: String? = null,
    onOpenEntry: (Long) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by Repository.version.collectAsState()
    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var entries by remember { mutableStateOf<List<Entry>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }

    LaunchedEffect(selectedType, version) {
        entries = runCatching { Repository.list(selectedType) }.getOrDefault(emptyList())
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            var added = 0
            uris.forEach { if (Repository.importUri(it).id > 0) added++ }
            Toast.makeText(context, "已导入 $added 个文件", Toast.LENGTH_SHORT).show()
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        Toast.makeText(context, if (hasAllFiles(context)) "已授权，可以再点一次扫描" else "未授权，仍可使用导入", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            when (selectedType) {
                Entry.TYPE_IMAGE -> "相册"
                Entry.TYPE_VIDEO -> "视频"
                Entry.TYPE_AUDIO -> "音频"
                Entry.TYPE_DOCUMENT -> "文档"
                Entry.TYPE_FILE -> "文件"
                else -> "资料库"
            },
            onBack = onBack,
            actions = {
                IconButton(onClick = { runCatching { importLauncher.launch(arrayOf("*/*")) } }) {
                    Icon(Icons.Outlined.Add, contentDescription = "导入")
                }
                IconButton(onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !hasAllFiles(context)) {
                        runCatching {
                            permissionLauncher.launch(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")))
                        }.onFailure { Toast.makeText(context, "无法打开授权页，仍可使用导入", Toast.LENGTH_SHORT).show() }
                    } else {
                        scope.launch {
                            scanning = true
                            val count = Repository.addScannedFiles()
                            scanning = false
                            Toast.makeText(context, "扫描完成，新增 $count 条", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "扫描公共目录")
                }
            },
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(null to "全部", Entry.TYPE_IMAGE to "图片", Entry.TYPE_VIDEO to "视频",
                Entry.TYPE_AUDIO to "音频", Entry.TYPE_DOCUMENT to "文档", Entry.TYPE_FILE to "文件",
                Entry.TYPE_NOTE to "笔记", Entry.TYPE_MEMO to "备忘").forEach { (t, label) ->
                TagChip(label, selected = selectedType == t) { selectedType = t }
            }
        }
        if (scanning) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.padding(end = 10.dp), strokeWidth = 2.dp)
                Text("正在扫描公共目录…", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (selectedType == Entry.TYPE_IMAGE && entries.isNotEmpty()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(entries, key = { it.id }) { entry ->
                    Box(
                        Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onOpenEntry(entry.id) },
                    ) {
                        if (entry.filePath != null) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(File(entry.filePath)).crossfade(true).build(),
                                contentDescription = entry.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.align(Alignment.Center))
                        }
                    }
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
                if (entries.isEmpty()) {
                    item {
                        EmptyState("这里还没有内容", "导入文件，或授权后扫描手机公共目录") {
                            Button(onClick = { runCatching { importLauncher.launch(arrayOf("*/*")) } }) { Text("导入文件") }
                        }
                    }
                } else {
                    items(entries, key = { it.id }) { entry ->
                        EntryRow(entry, onClick = { onOpenEntry(entry.id) })
                    }
                }
            }
        }
    }
}

private fun hasAllFiles(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.R || runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
