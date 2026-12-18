package com.localhub.app.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import com.localhub.app.core.AppLog
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * 文件本体存储。默认放应用外部私有目录；
 * 用户开启“公共目录模式”且系统已授予所有文件访问时，改写公共 LocalHub 目录。
 * 任一路径不可用都自动降级，不影响应用其它功能。
 */
class StorageManager(private val context: Context) {
    private val publicRoot: File
        get() = File(Environment.getExternalStorageDirectory(), "LocalHub")
    private val privateRoot: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "LocalHub")

    fun hasAllFilesAccess(): Boolean = runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)

    fun root(): File {
        val wantPublic = com.localhub.app.core.SettingsRepository.state.value.publicStorage && hasAllFilesAccess()
        val dir = if (wantPublic) publicRoot else privateRoot
        runCatching { dir.mkdirs() }
        return dir
    }

    fun isPublicActive(): Boolean = root().absolutePath == publicRoot.absolutePath

    fun dirFor(type: String): File {
        val name = when (type) {
            Entry.TYPE_IMAGE -> "images"
            Entry.TYPE_VIDEO -> "videos"
            Entry.TYPE_AUDIO -> "audio"
            Entry.TYPE_DOCUMENT -> "documents"
            else -> "files"
        }
        return File(root(), name).apply { runCatching { mkdirs() } }
    }

    fun notesDir(): File = File(root(), "notes").apply { runCatching { mkdirs() } }

    fun freeSpace(): Long = runCatching { root().usableSpace }.getOrDefault(0L)

    fun totalUsed(): Long = runCatching {
        root().walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    data class Imported(val file: File, val displayName: String, val size: Long, val hash: String)

    fun importUri(uri: Uri, typeHint: String?, source: String = "导入"): Result<Imported> = runCatching {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: typeHint
        val name = queryName(uri) ?: "导入_${System.currentTimeMillis()}"
        val type = EntryTypes.fromMime(mime, name)
        val dir = dirFor(type)
        dir.mkdirs()
        val temp = File(context.cacheDir, "import_${System.currentTimeMillis()}.tmp")
        var copied = 0L
        resolver.openInputStream(uri)?.use { input ->
            FileOutputStream(temp).use { output ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    copied += n
                    output.write(buf, 0, n)
                }
            }
        } ?: error("无法读取所选文件")
        if (copied <= 0L) error("文件为空或读取失败")
        if (freeSpace() in 1 until copied * 2) error("剩余空间不足，需要约 ${copied / 1024 / 1024} MB")
        val safeName = sanitize(name)
        val target = uniqueFile(dir, safeName)
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        val hash = sha256(target)
        AppLog.i("Storage", "导入文件 ${target.name} (${copied}B) 来源=$source")
        Imported(target, name, copied, hash)
    }.onFailure { AppLog.e("Storage", "导入失败", it) }

    private fun queryName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    fun sanitize(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "_").trim().ifBlank { "未命名" }
        return if (cleaned.length > 120) cleaned.take(100) + cleaned.substringAfterLast('.', "") else cleaned
    }

    private fun uniqueFile(dir: File, name: String): File {
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var candidate = File(dir, name)
        var i = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base($i)$ext")
            i++
        }
        return candidate
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun deleteFile(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        return runCatching {
            val f = File(path)
            if (f.exists() && f.absolutePath.startsWith(root().absolutePath)) f.delete() else false
        }.getOrDefault(false)
    }

    fun uniqueName(base: String, ext: String): String =
        if (ext.isBlank()) base else if (base.endsWith(".$ext")) base else "$base.$ext"
}
