package com.localhub.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.localhub.app.core.AppLog

@Composable
fun LogsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    fun refresh() { text = runCatching { AppLog.readAll() }.getOrDefault("暂无日志") }
    LaunchedEffect(Unit) { refresh() }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("日志", onBack = onBack, actions = {
            IconButton(onClick = { refresh() }) { Icon(Icons.Outlined.Refresh, contentDescription = "刷新") }
            IconButton(onClick = {
                runCatching {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm.setPrimaryClip(ClipData.newPlainText("本地仓日志", text.takeLast(60_000)))
                    Toast.makeText(context, "日志已复制", Toast.LENGTH_SHORT).show()
                }
            }) { Icon(Icons.Outlined.ContentCopy, contentDescription = "复制") }
            IconButton(onClick = {
                AppLog.clear(); refresh(); Toast.makeText(context, "已清空", Toast.LENGTH_SHORT).show()
            }) { Icon(Icons.Outlined.Delete, contentDescription = "清空") }
        })
        Text("日志按大小滚动保留，崩溃单独记录。复制后可在急救入口或别处查看。",
            Modifier.padding(horizontal = 20.dp, vertical = 6.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
        Text(
            text.takeLast(120_000),
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = FontFamily.Monospace,
            overflow = TextOverflow.Clip,
        )
    }
}
