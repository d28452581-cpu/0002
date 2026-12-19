package com.localhub.app.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import com.localhub.app.core.AppLog
import java.io.File
import java.io.FileOutputStream

/** 视频首帧缩略图。生成失败只返回 null，预览会降级为类型图标，不影响播放或条目数据。 */
object ThumbnailStore {
    fun file(context: Context, entryId: Long): File = File(context.filesDir, "thumbnails").apply { runCatching { mkdirs() } }
        .let { File(it, "$entryId.jpg") }

    fun existing(context: Context, entry: Entry): File? {
        val target = file(context, entry.id)
        if (target.exists() && target.length() > 0L) return target
        if (entry.type != Entry.TYPE_VIDEO) return null
        val source = entry.filePath?.let(::File) ?: return null
        if (!source.exists()) return null
        return runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(source.absolutePath)
                val bitmap = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
                    ?: return@runCatching null
                FileOutputStream(target).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
                if (target.length() > 0L) target else null
            } finally {
                runCatching { retriever.release() }
            }
        }.onFailure { AppLog.w("Thumbnail", "生成视频预览失败 #${entry.id}", it) }.getOrNull()
    }
}
