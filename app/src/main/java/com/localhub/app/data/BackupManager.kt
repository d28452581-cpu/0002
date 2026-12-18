package com.localhub.app.data

import android.content.Context
import android.net.Uri
import com.localhub.app.core.AppLog
import com.localhub.app.core.Capabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 备份：数据库快照 + 全部文件打包成一个标准 ZIP，可经系统选择器存到任意位置。 */
object BackupManager {
    suspend fun export(context: Context, uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val db = Repository.db
            runCatching { db.writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() } }
                .onFailure { AppLog.w("Backup", "WAL checkpoint 失败，继续复制主库", it) }
            val dbFile = context.getDatabasePath(HubDatabase.NAME)
            if (!dbFile.exists()) error("数据库文件不存在")
            val snapshot = File(context.cacheDir, "backup_hub.db")
            dbFile.copyTo(snapshot, overwrite = true)
            val root = Repository.storage.root()
            var fileCount = 0
            val out = context.contentResolver.openOutputStream(uri) ?: error("无法写入所选位置")
            BufferedOutputStream(out).use { bos ->
                ZipOutputStream(bos).use { zip ->
                    fun add(name: String, file: File) {
                        if (!file.exists() || !file.isFile) return
                        zip.putNextEntry(ZipEntry(name))
                        file.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                    add("hub.db", snapshot)
                    val manifest = buildString {
                        append("LocalHub backup\n")
                        append("time=").append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())).append('\n')
                        append("entries=").append(runCatching { Repository.status().total }.getOrDefault(0)).append('\n')
                        append("capabilities=").append(Capabilities.list.size).append('\n')
                    }
                    zip.putNextEntry(ZipEntry("manifest.txt"))
                    zip.write(manifest.toByteArray())
                    zip.closeEntry()
                    if (root.exists()) {
                        root.walkTopDown().filter { it.isFile }.forEach { f ->
                            val rel = runCatching { f.relativeTo(root).path }.getOrNull() ?: return@forEach
                            add("files/$rel", f)
                            fileCount++
                        }
                    }
                }
            }
            snapshot.delete()
            AppLog.i("Backup", "备份完成：$fileCount 个文件")
            fileCount
        }.onFailure { AppLog.e("Backup", "备份失败", it) }
    }
}
