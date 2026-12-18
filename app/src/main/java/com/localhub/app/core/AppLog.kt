package com.localhub.app.core

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedDeque

/**
 * 应用内日志总线。所有模块都通过它写日志，写入失败也绝不抛出异常。
 * 日志按大小滚动，保留三份；崩溃单独写 crash.log。
 */
object AppLog {
    private const val MAX_BYTES = 512 * 1024L
    private const val MAX_FILES = 3
    private val recent = ConcurrentLinkedDeque<String>()
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.getDefault())
    @Volatile private var logDir: File? = null
    @Volatile var initialized = false
        private set

    fun init(context: Context) {
        if (initialized) return
        runCatching {
            logDir = File(context.filesDir, "logs").apply { mkdirs() }
            initialized = true
            i("AppLog", "日志系统启动，版本 ${Build.VERSION.RELEASE} / SDK ${Build.VERSION.SDK_INT}")
        }
    }

    fun i(tag: String, message: String) = write("I", tag, message, null)
    fun w(tag: String, message: String, t: Throwable? = null) = write("W", tag, message, t)
    fun e(tag: String, message: String, t: Throwable? = null) = write("E", tag, message, t)

    @Synchronized
    private fun write(level: String, tag: String, message: String, t: Throwable?) {
        val line = buildString {
            append(timeFormat.format(Date()))
            append(' ').append(level).append('/').append(tag).append(": ").append(message)
            if (t != null) {
                append('\n').append(t.stackTraceToString().take(4000))
            }
        }
        recent.addLast(line)
        while (recent.size > 300) recent.pollFirst()
        val dir = logDir ?: return
        runCatching {
            val file = File(dir, "app.log")
            if (file.exists() && file.length() > MAX_BYTES) roll(dir)
            file.appendText(line + "\n")
        }
    }

    private fun roll(dir: File) {
        runCatching {
            for (i in MAX_FILES - 1 downTo 1) {
                val from = File(dir, if (i == 1) "app.log" else "app.$i.log")
                val to = File(dir, "app.${i + 1}.log")
                if (from.exists()) {
                    if (to.exists()) to.delete()
                    from.renameTo(to)
                }
            }
        }
    }

    fun writeCrash(t: Throwable) {
        val text = buildString {
            append("时间: ").append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())).append('\n')
            append("线程: ").append(Thread.currentThread().name).append('\n')
            append("设备: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(" / Android ").append(Build.VERSION.RELEASE).append('\n')
            append(t.stackTraceToString())
        }
        runCatching {
            val dir = logDir ?: return
            File(dir, "crash.log").appendText("\n===== CRASH =====\n$text\n")
        }
        e("Crash", "未捕获异常", t)
    }

    fun readAll(): String {
        val dir = logDir ?: return recent.joinToString("\n")
        val files = listOf("crash.log", "app.log", "app.2.log", "app.3.log", "app.4.log")
        val content = files.mapNotNull { name ->
            val f = File(dir, name)
            if (f.exists()) "----- $name -----\n" + runCatching { f.readText() }.getOrDefault("") else null
        }
        return if (content.isEmpty()) recent.joinToString("\n") else content.joinToString("\n")
    }

    fun recentText(): String = recent.joinToString("\n")

    fun clear() {
        recent.clear()
        runCatching { logDir?.listFiles()?.forEach { it.delete() } }
    }

    fun logDir(): File? = logDir
}
