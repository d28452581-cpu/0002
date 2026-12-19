package com.localhub.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.localhub.app.data.Entry
import com.localhub.app.data.EntryExtra
import com.localhub.app.data.Repository
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun EntryInfoScreen(entryId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var entry by remember(entryId) { mutableStateOf<Entry?>(null) }
    var loaded by remember(entryId) { mutableStateOf(false) }
    var title by remember(entryId) { mutableStateOf("") }
    var description by remember(entryId) { mutableStateOf("") }
    var category by remember(entryId) { mutableStateOf("") }
    var tags by remember(entryId) { mutableStateOf("") }
    var sourceUrl by remember(entryId) { mutableStateOf("") }
    var remark by remember(entryId) { mutableStateOf("") }
    var customFields by remember(entryId) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var addedAt by remember(entryId) { mutableStateOf(0L) }
    var saving by remember(entryId) { mutableStateOf(false) }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val ok = Repository.setCoverFromUri(entryId, uri)
            entry = runCatching { Repository.get(entryId) }.getOrNull()
            Toast.makeText(context, if (ok) "封面已更新" else "封面保存失败", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(entryId) {
        val loadedEntry = runCatching { Repository.get(entryId) }.getOrNull()
        entry = loadedEntry
        loadedEntry?.let { e ->
            title = e.title
            description = e.description
            category = e.categoryPath
            tags = e.tagList.joinToString(",")
            sourceUrl = e.sourceUrl
            remark = e.remark
            customFields = e.customFields
            addedAt = e.effectiveAddedAt
        }
        loaded = true
    }

    val current = entry
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(
            title = "编辑信息",
            onBack = onBack,
            actions = {
                if (current != null) {
                    TextButton(
                        enabled = !saving,
                        onClick = {
                            if (title.isBlank()) {
                                Toast.makeText(context, "标题不能为空", Toast.LENGTH_SHORT).show()
                                return@TextButton
                            }
                            saving = true
                            scope.launch {
                                val ok = Repository.updateInfo(
                                    id = current.id,
                                    title = title,
                                    description = description,
                                    tags = tags,
                                    category = category,
                                    sourceUrl = sourceUrl,
                                    remark = remark,
                                    addedAt = addedAt,
                                )
                                val extraOk = if (ok) Repository.updateCustomFields(current.id, customFields) else false
                                saving = false
                                Toast.makeText(
                                    context,
                                    if (ok && extraOk) "信息已保存" else "保存失败，请查看急救日志",
                                    Toast.LENGTH_SHORT,
                                ).show()
                                if (ok && extraOk) onBack()
                            }
                        },
                    ) { Text(if (saving) "保存中" else "保存") }
                }
            },
        )

        if (loaded && current == null) {
            EmptyState("条目不存在", "它可能已经被删除")
        } else if (current != null) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { SectionTitle("基本信息") }
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextField(
                                value = title,
                                onValueChange = { title = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("标题") },
                                singleLine = true,
                            )
                            TextField(
                                value = description,
                                onValueChange = { description = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("一句话描述") },
                                placeholder = { Text("自由文本，不限制长度") },
                                minLines = 3,
                                maxLines = 6,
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
                                "分类使用 / 分层，层级不设上限。例如“工作/合同/2026”会形成三级分类。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                            )
                            TextField(
                                value = tags,
                                onValueChange = { tags = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("标签") },
                                placeholder = { Text("例如：项目/甲, 客户/华东") },
                                minLines = 1,
                                maxLines = 4,
                            )
                            Text(
                                "多个标签用逗号分隔；每个标签也能用 / 无限分层。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                            )
                        }
                    }
                }

                item { SectionTitle("来源与备注") }
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextField(
                                value = sourceUrl,
                                onValueChange = { sourceUrl = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("来源链接") },
                                placeholder = { Text("https://…") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            )
                            TextField(
                                value = remark,
                                onValueChange = { remark = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("自定义备注") },
                                placeholder = { Text("补充说明、版本、人物、地点等") },
                                minLines = 4,
                                maxLines = 10,
                            )
                        }
                    }
                }

                item { SectionTitle("自定义信息") }
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "作者、来源、地点、版本等都可以自己加；不限制条数。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                            )
                            customFields.forEachIndexed { index, field ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    TextField(
                                        value = field.first,
                                        onValueChange = { value ->
                                            customFields = customFields.toMutableList().also { it[index] = value to customFields[index].second }
                                        },
                                        modifier = Modifier.weight(0.85f),
                                        label = { Text("名称") },
                                        singleLine = true,
                                    )
                                    TextField(
                                        value = field.second,
                                        onValueChange = { value ->
                                            customFields = customFields.toMutableList().also { it[index] = customFields[index].first to value }
                                        },
                                        modifier = Modifier.weight(1.4f),
                                        label = { Text("内容") },
                                        singleLine = true,
                                    )
                                    IconButton(onClick = {
                                        customFields = customFields.toMutableList().also { it.removeAt(index) }
                                    }) { Icon(Icons.Outlined.Delete, contentDescription = "删除") }
                                }
                            }
                            TextButton(onClick = { customFields = customFields + ("" to "") }) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.padding(end = 5.dp))
                                Text("添加一条")
                            }
                        }
                    }
                }

                item { SectionTitle("封面") }
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (current.coverPath != null) {
                                EntryThumb(current, Modifier.fillMaxWidth().height(160.dp))
                            }
                            Text(
                                if (current.coverPath != null) "首页和详情会优先显示这张封面。" else "可选：为文档、合集或条目选一张封面；不设置也能正常使用。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { coverPicker.launch("image/*") }) { Text("选择图片") }
                                if (current.type == Entry.TYPE_VIDEO) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            val ok = Repository.useThumbnailAsCover(current.id)
                                            entry = runCatching { Repository.get(current.id) }.getOrNull()
                                            Toast.makeText(context, if (ok) "已使用视频首帧" else "暂时无法提取首帧", Toast.LENGTH_SHORT).show()
                                        }
                                    }) { Text("用视频首帧") }
                                }
                                if (current.coverPath != null) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            val ok = Repository.updateCoverPath(current.id, null)
                                            entry = runCatching { Repository.get(current.id) }.getOrNull()
                                            Toast.makeText(context, if (ok) "封面已清除" else "清除失败", Toast.LENGTH_SHORT).show()
                                        }
                                    }) { Text("清除封面") }
                                }
                            }
                        }
                    }
                }

                item { SectionTitle("图标") }
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "给条目换一个更容易辨认的图标；不设置就按类型显示。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    null to "默认",
                                    "folder" to "文件夹",
                                    "image" to "图片",
                                    "movie" to "视频",
                                    "document" to "文档",
                                    "audio" to "音频",
                                    "star" to "星标",
                                ).chunked(4).forEach { row ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        row.forEach { (key, label) ->
                                            TagChip(label, current.iconKey == key) {
                                                scope.launch {
                                                    val ok = Repository.updateIconKey(current.id, key)
                                                    entry = runCatching { Repository.get(current.id) }.getOrNull()
                                                    if (!ok) Toast.makeText(context, "图标保存失败", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item { SectionTitle("时间与来源") }
                item {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            InfoTimeRow(
                                label = "添加时间",
                                value = formatFullDate(if (addedAt > 0L) addedAt else current.effectiveAddedAt),
                                action = "修改",
                                onAction = {
                                    pickDateTime(context, if (addedAt > 0L) addedAt else current.effectiveAddedAt) {
                                        addedAt = it
                                    }
                                },
                            )
                            InfoReadOnlyRow("入库时间", formatFullDate(current.effectiveStoredAt))
                            InfoReadOnlyRow("创建时间", formatFullDate(current.createdAt))
                            InfoReadOnlyRow("来源渠道", current.source.ifBlank { "未知" })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoTimeRow(label: String, value: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Outlined.Schedule,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f))
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
        TextButton(onClick = onAction) { Text(action) }
    }
}

@Composable
private fun InfoReadOnlyRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f))
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun pickDateTime(context: android.content.Context, initial: Long, onPicked: (Long) -> Unit) {
    val initialCalendar = Calendar.getInstance().apply { timeInMillis = initial.coerceAtLeast(0L) }
    val picked = Calendar.getInstance()
    DatePickerDialog(
        context,
        { _, year, month, day ->
            picked.set(Calendar.YEAR, year)
            picked.set(Calendar.MONTH, month)
            picked.set(Calendar.DAY_OF_MONTH, day)
            TimePickerDialog(
                context,
                { _, hour, minute ->
                    picked.set(Calendar.HOUR_OF_DAY, hour)
                    picked.set(Calendar.MINUTE, minute)
                    picked.set(Calendar.SECOND, 0)
                    picked.set(Calendar.MILLISECOND, 0)
                    onPicked(picked.timeInMillis)
                },
                initialCalendar.get(Calendar.HOUR_OF_DAY),
                initialCalendar.get(Calendar.MINUTE),
                true,
            ).show()
        },
        initialCalendar.get(Calendar.YEAR),
        initialCalendar.get(Calendar.MONTH),
        initialCalendar.get(Calendar.DAY_OF_MONTH),
    ).show()
}
