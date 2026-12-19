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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Article
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.localhub.app.RescueActivity
import com.localhub.app.FloatingCaptureService
import com.localhub.app.core.AppSettings
import com.localhub.app.core.Capabilities
import com.localhub.app.core.SettingsRepository
import com.localhub.app.core.ThemeMode
import com.localhub.app.data.BackupManager
import com.localhub.app.data.HubStatus
import com.localhub.app.data.Repository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    onOpenStatus: () -> Unit,
    onOpenCapabilities: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onBack: (() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by SettingsRepository.state.collectAsState()
    val version by Repository.version.collectAsState()
    var status by remember { mutableStateOf<HubStatus?>(null) }
    var editColor by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var showAbout by remember { mutableStateOf(false) }
    var backupRunning by remember { mutableStateOf(false) }

    LaunchedEffect(version, settings.publicStorage) {
        status = runCatching { Repository.status() }.getOrNull()
    }

    val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            val newPath = withContext(Dispatchers.IO) {
                runCatching {
                    val dest = File(context.filesDir, "background_${System.currentTimeMillis()}.img")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { input.copyTo(it) }
                    } ?: error("无法读取图片")
                    if (dest.length() <= 0) error("图片为空")
                    val old = SettingsRepository.state.value.backgroundPath
                    if (old != null && old.startsWith(context.filesDir.absolutePath) && old.contains("background_")) {
                        runCatching { File(old).delete() }
                    }
                    dest.absolutePath
                }.onFailure { com.localhub.app.core.AppLog.w("Settings", "复制背景图失败", it) }.getOrNull()
            }
            if (newPath != null) {
                SettingsRepository.setBackground(newPath)
                Toast.makeText(context, "背景图已应用", Toast.LENGTH_SHORT).show()
            } else Toast.makeText(context, "背景图设置失败，已保留原背景", Toast.LENGTH_SHORT).show()
        }
    }

    val overlayLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Settings.canDrawOverlays(context)) {
            SettingsRepository.setFloatingOverlay(true)
            FloatingCaptureService.start(context)
            Toast.makeText(context, "悬浮入口已开启", Toast.LENGTH_SHORT).show()
        } else {
            SettingsRepository.setFloatingOverlay(false)
            Toast.makeText(context, "没有获得叠加显示权限", Toast.LENGTH_SHORT).show()
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            backupRunning = true
            val result = BackupManager.export(context, uri)
            backupRunning = false
            Toast.makeText(context,
                result.fold({ "备份完成，包含 $it 个文件" }, { "备份失败：${it.message}" }),
                Toast.LENGTH_LONG).show()
        }
    }

    val allFilesLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
            SettingsRepository.setPublicStorage(true)
            Toast.makeText(context, "已切换到公共目录", Toast.LENGTH_SHORT).show()
        } else Toast.makeText(context, "未授权，继续使用私有目录", Toast.LENGTH_SHORT).show()
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("设置", onBack = onBack)
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 40.dp)) {
            item { SectionTitle("外观") }
            item {
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("主题", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            listOf(ThemeMode.DARK to "深色", ThemeMode.LIGHT to "浅色", ThemeMode.BLACK to "纯黑").forEach { (mode, label) ->
                                TagChip(label, settings.themeMode == mode) { SettingsRepository.setTheme(mode) }
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        ColorSettingRow("主色调", Color(settings.primaryColor)) { editColor = "primary" to settings.primaryColor }
                        Spacer(Modifier.height(8.dp))
                        ColorSettingRow("强调色", Color(settings.accentColor)) { editColor = "accent" to settings.accentColor }
                    }
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Wallpaper, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("背景图", Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { bgPicker.launch("image/*") }) { Text("选择") }
                            if (settings.backgroundPath != null) TextButton(onClick = {
                                SettingsRepository.setBackground(null)
                            }) { Text("移除") }
                        }
                        Text(
                            if (settings.backgroundPath == null) "当前使用纯色背景。图片会复制到应用私有目录。"
                            else "已设置背景。加载失败会自动降级为纯色，不会闪退。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        )
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(16.dp))) {
                            BackgroundContainer(settings) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("背景预览：文字应保持清楚", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        SliderRow("透明度", "${settings.backgroundAlpha}%", settings.backgroundAlpha.toFloat(), 0f, 100f) {
                            SettingsRepository.setAlpha(it.toInt())
                        }
                        SliderRow("模糊度", "${settings.backgroundBlur}px", settings.backgroundBlur.toFloat(), 0f, 25f) {
                            SettingsRepository.setBlur(it.toInt())
                        }
                        Text("背景图 + 透明度 + 模糊度会即时生效；遮罩会自动加深以保证文字可读。",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                    }
                }
            }

            item { SectionTitle("存储") }
            item {
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                Text("公共目录模式", style = MaterialTheme.typography.titleMedium)
                                Text("开启后文件写入公共 LocalHub 目录，电脑可用数据线直接取。", style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            }
                            Switch(checked = settings.publicStorage, onCheckedChange = { checked ->
                                if (!checked) SettingsRepository.setPublicStorage(false)
                                else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                                    Toast.makeText(context, "Android 11 以下请用系统选择器导入导出", Toast.LENGTH_SHORT).show()
                                } else if (!Environment.isExternalStorageManager()) {
                                    runCatching {
                                        allFilesLauncher.launch(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                            Uri.parse("package:${context.packageName}")))
                                    }.onFailure { Toast.makeText(context, "无法打开授权页", Toast.LENGTH_SHORT).show() }
                                } else SettingsRepository.setPublicStorage(true)
                            })
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("当前目录：${runCatching { Repository.storage.root().absolutePath }.getOrDefault("未初始化")}",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                        status?.let {
                            Spacer(Modifier.height(3.dp))
                            Text("已用 ${formatBytes(it.storageBytes)} · 剩余 ${formatBytes(it.freeBytes)}",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
                        }
                    }
                }
            }

            item { SectionTitle("数据") }
            item {
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp), onClick = {
                    if (!backupRunning) {
                        val name = "粮仓备份_" + SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date()) + ".zip"
                        runCatching { backupLauncher.launch(name) }
                    }
                }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(if (backupRunning) "正在打包…" else "导出完整备份", style = MaterialTheme.typography.titleMedium)
                            Text("数据库快照与全部文件打包成 ZIP；隐私条目与隐私文件不会进入备份", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                    }
                }
            }
            item {
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp), onClick = {
                    scope.launch {
                        val n = Repository.rebuildIndex()
                        Toast.makeText(context, "索引已重建：$n 条", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text("重建搜索索引", style = MaterialTheme.typography.titleMedium)
                            Text("索引是派生物，可随时重建，不影响原文件", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
                    }
                }
            }

            item { SectionTitle("隐私") }
            item { SettingsNavRow("隐私空间", "PIN 隐藏与私有目录隔离，不是加密", Icons.Outlined.Shield, onOpenPrivacy) }

            item { SectionTitle("系统") }
            item {
                GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text("悬浮入口", style = MaterialTheme.typography.titleMedium)
                            Text("从别的应用回来时保留一个可拖动小球；需要叠加显示权限，不读取屏幕内容", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        Switch(
                            checked = settings.floatingOverlay,
                            onCheckedChange = { checked ->
                                if (!checked) {
                                    SettingsRepository.setFloatingOverlay(false)
                                    FloatingCaptureService.stop(context)
                                } else if (Settings.canDrawOverlays(context)) {
                                    SettingsRepository.setFloatingOverlay(true)
                                    FloatingCaptureService.start(context)
                                } else {
                                    runCatching {
                                        overlayLauncher.launch(Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}"),
                                        ))
                                    }.onFailure {
                                        Toast.makeText(context, "无法打开叠加显示设置", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                        )
                    }
                }
            }
            item { SettingsNavRow("状态", "条目、索引与存储概况", Icons.Outlined.BarChart, onOpenStatus) }
            item { SettingsNavRow("能力清单", "已实现 / 部分 / 预留 / 不做", Icons.Outlined.Article, onOpenCapabilities) }
            item { SettingsNavRow("日志", "查看、复制运行日志", Icons.Outlined.BugReport, onOpenLogs) }
            item {
                SettingsNavRow("急救入口", "独立进程，主界面崩溃也能用", Icons.Outlined.Shield, {
                    runCatching { context.startActivity(Intent(context, RescueActivity::class.java)) }
                        .onFailure { Toast.makeText(context, "无法打开急救入口", Toast.LENGTH_SHORT).show() }
                })
            }
            item { SettingsNavRow("关于", "粮仓 1.1.0", Icons.Outlined.Info, { showAbout = true }) }
            item {
                Text("共登记 ${Capabilities.list.size} 项能力；本地数据默认不上传。",
                    Modifier.padding(20.dp), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
            }
        }
    }

    editColor?.let { (target, value) ->
        ColorPickerDialog(
            title = if (target == "primary") "选择主色调" else "选择强调色",
            initial = Color(value),
            onDismiss = { editColor = null },
        ) { picked ->
            if (target == "primary") SettingsRepository.setPrimary(picked) else SettingsRepository.setAccent(picked)
            editColor = null
        }
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("关于粮仓") },
            text = {
                Text("粮仓 1.1.0\n\n所有内容存在本机，索引与标签可重建。数据层失败会隔离并写日志，急救入口独立进程运行；界面渲染异常仍可能终止主进程。\n\n隐私空间是 PIN 隐藏与私有目录隔离，不是加密；隐私条目不会出现在普通列表、搜索和备份中。")
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("知道了") } },
        )
    }
}

@Composable
private fun ColorSettingRow(label: String, color: Color, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
        Text(label, Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.bodyLarge)
        Box(Modifier.size(26.dp).clip(CircleShape).background(color))
    }
}

@Composable
private fun SliderRow(label: String, valueLabel: String, value: Float, from: Float, to: Float, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(valueLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
        Slider(value = value, onValueChange = onChange, valueRange = from..to)
    }
}

@Composable
private fun SettingsNavRow(title: String, subtitle: String, icon: ImageVector, onClick: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp), onClick = onClick) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f))
        }
    }
}

@Composable
private fun ColorPickerDialog(title: String, initial: Color, onDismiss: () -> Unit = {}, onConfirm: (Color) -> Unit) {
    val argb = initial.toArgb()
    var r by remember { mutableStateOf(android.graphics.Color.red(argb)) }
    var g by remember { mutableStateOf(android.graphics.Color.green(argb)) }
    var b by remember { mutableStateOf(android.graphics.Color.blue(argb)) }
    val picked = Color(android.graphics.Color.rgb(r, g, b))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(picked))
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0xFF3F6FB5.toInt(), 0xFF2E7D6B.toInt(), 0xFF8E5BB5.toInt(), 0xFFB5543F.toInt(), 0xFFE0A458.toInt(), 0xFF5B6B7A.toInt()).forEach { preset ->
                        Box(Modifier.size(28.dp).clip(CircleShape).background(Color(preset)).clickable {
                            r = android.graphics.Color.red(preset)
                            g = android.graphics.Color.green(preset)
                            b = android.graphics.Color.blue(preset)
                        })
                    }
                }
                Spacer(Modifier.height(8.dp))
                listOf("R" to r, "G" to g, "B" to b).forEachIndexed { index, (label, value) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.size(width = 18.dp, height = 20.dp), style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = value.toFloat(),
                            onValueChange = {
                                if (index == 0) r = it.toInt() else if (index == 1) g = it.toInt() else b = it.toInt()
                            },
                            valueRange = 0f..255f,
                            modifier = Modifier.weight(1f),
                        )
                        Text(value.toString(), style = MaterialTheme.typography.labelSmall)
                    }
                }
                Text(String.format("#%06X", 0xFFFFFF and android.graphics.Color.rgb(r, g, b)),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(picked) }) { Text("应用") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
