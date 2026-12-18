package com.localhub.app.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.localhub.app.core.AppLog
import com.localhub.app.core.AppSettings
import com.localhub.app.core.ThemeMode
import java.io.File

/**
 * 全界面背景。图片加载失败或文件丢失时只保留渐变/纯色底，不抛异常。
 * 背景之上加自动遮罩，保证任何透明度/模糊度组合下文字可读。
 */
@Composable
fun BackgroundContainer(settings: AppSettings, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val context = LocalContext.current
    val path = settings.backgroundPath
    var loadFailed by remember(path) { mutableStateOf(false) }
    val dark = settings.themeMode != ThemeMode.LIGHT
    val base = if (settings.themeMode == ThemeMode.BLACK) Color.Black else MaterialTheme.colorScheme.background
    Box(modifier = modifier.fillMaxSize().background(base)) {
        if (!path.isNullOrBlank() && !loadFailed) {
            runCatching { File(path).exists() }.getOrDefault(false).let { exists ->
                if (exists) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(File(path)).crossfade(true).build(),
                        contentDescription = "背景图",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(settings.backgroundAlpha / 100f)
                            .then(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && settings.backgroundBlur > 0)
                                    Modifier.blur(settings.backgroundBlur.dp) else Modifier
                            ),
                        onError = {
                            loadFailed = true
                            AppLog.w("Background", "背景图加载失败，已降级为纯色", it.result.throwable)
                        },
                    )
                } else {
                    loadFailed = true
                }
            }
        }
        val scrimTop = if (dark) Color.Black.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.58f)
        val scrimBottom = if (dark) Color.Black.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.72f)
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(scrimTop, scrimBottom)))
        )
        content()
    }
}
