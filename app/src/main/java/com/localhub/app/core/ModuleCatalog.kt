package com.localhub.app.core

import android.content.Context
import com.localhub.app.data.BasicTextExtractor
import com.localhub.app.data.PdfTextExtractor

/** 核心模块登记。每个模块独立初始化，单个失败只影响自身。 */
object ModuleCatalog {
    val descriptors = listOf(
        SimpleModule("notes", "笔记与备忘录", "READY"),
        SimpleModule("library", "文件、相册与媒体", "READY"),
        SimpleModule("search", "统一搜索", "READY"),
        SimpleModule("appearance", "外观与背景", "READY"),
        SimpleModule("backup", "导出与备份", "READY"),
        SimpleModule("rescue", "日志与急救", "READY"),
        SimpleModule("ai_slot", "本地模型槽位", "PLANNED"),
        SimpleModule("webdav", "局域网访问", "PLANNED"),
        SimpleModule("ocr", "扫描与 OCR", "PLANNED"),
    )

    fun install(context: Context) {
        descriptors.forEach { ExtensionRegistry.register(it) }
        ExtensionRegistry.register(BasicTextExtractor())
        ExtensionRegistry.register(PdfTextExtractor(context))
        ExtensionRegistry.initializeAll(context)
    }
}

class SimpleModule(
    override val id: String,
    override val title: String,
    override val status: String,
) : FeatureModule {
    override fun initialize(context: Context): Result<Unit> {
        AppLog.i("Module", "模块就绪: $id")
        return Result.success(Unit)
    }
}
