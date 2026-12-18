package com.localhub.app.core

/**
 * 能力接口层。新功能只需实现接口并在 [ExtensionRegistry] 注册，
 * 主程序只依赖接口，不依赖具体实现，便于后续 AI 增量维护。
 */

/** 功能模块：可在状态页展示，可独立初始化，失败不阻塞其它模块。 */
interface FeatureModule {
    val id: String
    val title: String
    /** READY / PARTIAL / PLANNED / DISABLED */
    val status: String
    fun initialize(context: android.content.Context): Result<Unit>
}

/** 文本抽取器：文件入仓时抽取正文喂给搜索索引。 */
interface TextExtractor {
    fun supports(mime: String?, name: String): Boolean
    fun extract(file: java.io.File): Result<String>
}

/** AI 能力槽位：本版不内置模型，接口预留给后续离线/联网模型。 */
interface AiEngine {
    val id: String
    val displayName: String
    val ready: Boolean
    fun describeText(text: String): Result<String>
    fun describeImage(file: java.io.File): Result<String>
}

/** 向量索引槽位：预留给语义检索，未安装时搜索自动只用关键词。 */
interface VectorIndex {
    val ready: Boolean
    fun upsert(entryId: Long, text: String)
    fun search(query: String, limit: Int): List<Long>
}

/** 导出目标：新增网盘/局域网通道时实现此接口即可。 */
interface ExportTarget {
    val id: String
    val displayName: String
    fun export(file: java.io.File, mime: String): Result<Unit>
}

object ExtensionRegistry {
    private val modules = linkedMapOf<String, FeatureModule>()
    private val extractors = mutableListOf<TextExtractor>()
    private val exportTargets = linkedMapOf<String, ExportTarget>()
    @Volatile var aiEngine: AiEngine? = null
    @Volatile var vectorIndex: VectorIndex? = null

    fun register(module: FeatureModule) { modules[module.id] = module }
    fun register(extractor: TextExtractor) { extractors.add(extractor) }
    fun register(target: ExportTarget) { exportTargets[target.id] = target }
    fun modules(): List<FeatureModule> = modules.values.toList()
    fun extractors(): List<TextExtractor> = extractors.toList()
    fun exportTargets(): List<ExportTarget> = exportTargets.values.toList()

    fun initializeAll(context: android.content.Context) {
        modules.values.forEach { module ->
            runCatching { module.initialize(context) }
                .onFailure { AppLog.e("Modules", "模块 ${module.id} 初始化失败，已隔离", it) }
        }
    }

    fun extract(file: java.io.File, mime: String?, name: String): String? {
        for (extractor in extractors) {
            val result = runCatching {
                if (extractor.supports(mime, name)) extractor.extract(file) else null
            }.onFailure { AppLog.w("Extract", "抽取器失败: ${extractor.javaClass.simpleName}", it) }.getOrNull()
            if (result != null && result.isSuccess) return result.getOrNull()
        }
        return null
    }
}
