package com.localhub.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.localhub.app.core.AppLog
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val recordCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

@Composable
fun RecordScreen(onOpenEntry: (Long) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val version by Repository.version.collectAsState()
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var recording by remember { mutableStateOf(false) }
    var seconds by remember { mutableStateOf(0) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var currentFile by remember { mutableStateOf<File?>(null) }
    var audio by remember { mutableStateOf<List<Entry>>(emptyList()) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (!ok) Toast.makeText(context, "没有麦克风权限，无法录音", Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(version) {
        audio = runCatching { Repository.list(Entry.TYPE_AUDIO) }.getOrDefault(emptyList())
    }
    LaunchedEffect(recording) {
        while (recording) { delay(1000); seconds++ }
    }
    DisposableEffect(Unit) {
        onDispose {
            val file = currentFile
            val rec = recorder
            recording = false
            recorder = null
            currentFile = null
            runCatching { rec?.stop() }
            runCatching { rec?.release() }
            // 用户直接返回时也把已录内容入库，避免私有目录里留下孤儿文件。
            if (file != null && file.exists() && file.length() > 0) {
                recordCleanupScope.launch {
                    val outcome = Repository.ingestFile(file, Entry.TYPE_AUDIO, "录音")
                    AppLog.i("Record", "离开页面时保存录音 id=${outcome.id}")
                }
            } else runCatching { file?.delete() }
        }
    }

    fun startRecording() {
        runCatching {
            val dir = Repository.storage.dirFor(Entry.TYPE_AUDIO).apply { mkdirs() }
            val name = "录音_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date()) + ".m4a"
            val file = File(dir, name)
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioSamplingRate(44100)
            rec.setAudioEncodingBitRate(128_000)
            rec.setOutputFile(file.absolutePath)
            rec.prepare()
            rec.start()
            recorder = rec
            currentFile = file
            seconds = 0
            recording = true
            AppLog.i("Record", "开始录音 $name")
        }.onFailure {
            AppLog.e("Record", "开始录音失败", it)
            Toast.makeText(context, "无法开始录音：${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun stopRecording() {
        val file = currentFile
        val rec = recorder
        recording = false
        recorder = null
        currentFile = null
        runCatching { rec?.stop() }.onFailure { AppLog.w("Record", "停止录音异常（可能太短）", it) }
        runCatching { rec?.release() }
        if (file != null && file.exists() && file.length() > 0) {
            scope.launch {
                val outcome = Repository.ingestFile(file, Entry.TYPE_AUDIO, "录音")
                Toast.makeText(context, if (outcome.id > 0) "录音已保存" else "录音保存失败", Toast.LENGTH_SHORT).show()
            }
        } else {
            runCatching { file?.delete() }
            Toast.makeText(context, "录音太短，已丢弃", Toast.LENGTH_SHORT).show()
        }
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("录音", onBack = onBack)
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (recording) "正在录音" else "语音备忘",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(8.dp))
            Text(formatSeconds(seconds), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.size(96.dp).clip(CircleShape)
                    .background(if (recording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.IconButton(onClick = {
                    if (recording) stopRecording()
                    else if (granted) startRecording()
                    else permission.launch(Manifest.permission.RECORD_AUDIO)
                }, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        if (recording) Icons.Outlined.Stop else Icons.Outlined.Mic,
                        contentDescription = if (recording) "停止" else "开始录音",
                        tint = if (recording) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(42.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                if (!granted) "需要麦克风权限，点按钮授权" else if (recording) "再点一次停止并保存" else "点一下开始录音",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
            )
        }
        Text("最近录音", Modifier.padding(horizontal = 20.dp, vertical = 6.dp), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
            if (audio.isEmpty()) {
                item { EmptyState("还没有录音", "录一段语音备忘，会自动进入资料库") }
            } else {
                items(audio, key = { it.id }) { e -> EntryRow(e, onClick = { onOpenEntry(e.id) }) }
            }
        }
    }
}

private fun formatSeconds(s: Int): String = "%02d:%02d".format(s / 60, s % 60)
