package com.localhub.app.ui

import android.media.MediaPlayer
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PlayerScreen(entryId: Long, onBack: () -> Unit) {
    val context = LocalContext.current
    var entry by remember { mutableStateOf<Entry?>(null) }
    LaunchedEffect(entryId) {
        entry = runCatching { Repository.get(entryId) }.getOrNull()
        runCatching { Repository.recordAccess(entryId) }
    }
    val e = entry
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(e?.title ?: "播放", onBack = onBack)
        if (e == null || e.filePath == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("文件不存在") }
        } else if (!File(e.filePath).exists()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("原文件已被移动或删除") }
        } else if (e.type == Entry.TYPE_VIDEO) {
            VideoPlayer(File(e.filePath), e.id)
        } else {
            AudioPlayer(File(e.filePath), e.title)
        }
    }
}

@Composable
private fun VideoPlayer(file: File, entryId: Long) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var videoView by remember { mutableStateOf<VideoView?>(null) }
    var extracting by remember { mutableStateOf(false) }
    DisposableEffect(file) {
        onDispose { runCatching { videoView?.stopPlayback() } }
    }
    Box(Modifier.fillMaxSize().padding(12.dp).clip(RoundedCornerShape(18.dp)).background(androidx.compose.ui.graphics.Color.Black)) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    val uri = runCatching {
                        FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
                    }.getOrNull()
                    setMediaController(MediaController(ctx).apply { setAnchorView(this@apply) })
                    if (uri != null) {
                        setVideoURI(uri)
                        setOnPreparedListener { it.isLooping = false; start() }
                        setOnErrorListener { _, _, _ ->
                            android.widget.Toast.makeText(ctx, "这个视频无法播放", android.widget.Toast.LENGTH_SHORT).show()
                            true
                        }
                    }
                    videoView = this
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        androidx.compose.material3.Button(
            onClick = {
                if (extracting) return@Button
                val at = videoView?.currentPosition?.toLong() ?: 0L
                extracting = true
                scope.launch {
                    val ok = Repository.saveVideoFrameAsCover(entryId, at)
                    extracting = false
                    android.widget.Toast.makeText(
                        context,
                        if (ok) "已把当前画面设为封面" else "抽帧失败，视频仍可播放",
                        android.widget.Toast.LENGTH_SHORT,
                    ).show()
                }
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
        ) { Text(if (extracting) "处理中" else "截当前帧") }
    }
}

@Composable
private fun AudioPlayer(file: File, title: String) {
    val context = LocalContext.current
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var duration by remember { mutableStateOf(0) }
    var position by remember { mutableStateOf(0) }
    var speed by remember { mutableStateOf(1f) }
    var error by remember { mutableStateOf<String?>(null) }

    DisposableEffect(file) {
        val mp = MediaPlayer()
        runCatching {
            mp.setDataSource(file.absolutePath)
            mp.prepare()
            duration = mp.duration.coerceAtLeast(0)
            runCatching { mp.playbackParams = mp.playbackParams.setSpeed(speed) }
            mp.setOnCompletionListener { playing = false; position = 0 }
        }.onFailure { error = it.message; AppLogAudio("加载音频失败", it) }
        player = mp
        onDispose { runCatching { mp.release() } }
    }

    LaunchedEffect(playing, player) {
        while (playing) {
            runCatching {
                player?.let { position = it.currentPosition; if (!it.isPlaying) playing = false }
            }
            delay(400)
        }
    }

    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(40.dp))
        Box(
            Modifier.size(180.dp).clip(RoundedCornerShape(40.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Audiotrack, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
        }
        Spacer(Modifier.height(22.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2)
        Spacer(Modifier.height(20.dp))
        Slider(
            value = if (duration > 0) position.toFloat() / duration else 0f,
            onValueChange = { v ->
                if (duration > 0) {
                    position = (v * duration).toInt()
                    runCatching { player?.seekTo(position) }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(position), style = MaterialTheme.typography.labelSmall)
            Text(formatDuration(duration), style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = {
            val next = when (speed) {
                1f -> 1.25f
                1.25f -> 1.5f
                1.5f -> 2f
                else -> 1f
            }
            speed = next
            runCatching { player?.playbackParams = player!!.playbackParams.setSpeed(next) }
                .onFailure { error = it.message }
        }) { Text("播放速度 ${if (speed == 1f) "1.0" else speed}x") }
        IconButton(
            onClick = {
                val mp = player ?: return@IconButton
                runCatching {
                    if (mp.isPlaying) { mp.pause(); playing = false } else { mp.start(); playing = true }
                }.onFailure { error = it.message }
            },
            modifier = Modifier.size(72.dp),
        ) {
            Icon(
                if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                contentDescription = if (playing) "暂停" else "播放",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
        }
        error?.let {
            Spacer(Modifier.height(12.dp))
            Text("无法播放：$it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun formatDuration(ms: Int): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

private fun AppLogAudio(msg: String, t: Throwable) = com.localhub.app.core.AppLog.w("Player", msg, t)
