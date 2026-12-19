package com.localhub.app.data

data class Entry(
    val id: Long = 0,
    val type: String,
    val title: String,
    val content: String = "",
    val filePath: String? = null,
    val mime: String? = null,
    val size: Long = 0,
    val hash: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val accessedAt: Long = System.currentTimeMillis(),
    val accessCount: Int = 0,
    val favorite: Boolean = false,
    val source: String = "",
    val tags: String = "",
    val description: String = "",
    val category: String = "",
    val sourceUrl: String = "",
    val remark: String = "",
    val addedAt: Long = 0L,
    val storedAt: Long = 0L,
    val extra: String = "",
    val progress: Float = 0f,
    val reminderAt: Long? = null,
    val deletedAt: Long? = null,
    val pinned: Boolean = false,
    val isPrivate: Boolean = false,
) {
    val isNote: Boolean get() = type == TYPE_NOTE || type == TYPE_MEMO
    val isCollection: Boolean get() = type == TYPE_COLLECTION
    val tagList: List<String>
        get() = Taxonomy.normalizeTagList(tags)
    val categoryPath: String
        get() = Taxonomy.normalizePath(category)
    val effectiveAddedAt: Long get() = if (addedAt > 0L) addedAt else createdAt
    val effectiveStoredAt: Long get() = if (storedAt > 0L) storedAt else createdAt
    val customFields: List<Pair<String, String>> get() = EntryExtra.customFields(extra)
    val groupIds: List<Long> get() = EntryExtra.groupIds(extra)
    val coverPath: String? get() = EntryExtra.coverPath(extra)
    val iconKey: String? get() = EntryExtra.iconKey(extra)

    companion object {
        const val TYPE_NOTE = "note"
        const val TYPE_MEMO = "memo"
        const val TYPE_FILE = "file"
        const val TYPE_IMAGE = "image"
        const val TYPE_VIDEO = "video"
        const val TYPE_AUDIO = "audio"
        const val TYPE_DOCUMENT = "document"
        const val TYPE_LINK = "link"
        const val TYPE_COLLECTION = "collection"
    }
}

data class NoteVersion(val id: Long, val entryId: Long, val content: String, val savedAt: Long)

object EntryTypes {
    fun label(type: String): String = when (type) {
        Entry.TYPE_NOTE -> "笔记"
        Entry.TYPE_MEMO -> "备忘录"
        Entry.TYPE_IMAGE -> "图片"
        Entry.TYPE_VIDEO -> "视频"
        Entry.TYPE_AUDIO -> "音频"
        Entry.TYPE_DOCUMENT -> "文档"
        Entry.TYPE_LINK -> "网摘"
        Entry.TYPE_COLLECTION -> "合集"
        else -> "文件"
    }

    fun fromMime(mime: String?, name: String): String {
        val m = mime?.lowercase().orEmpty()
        val n = name.lowercase()
        return when {
            m.startsWith("image/") -> Entry.TYPE_IMAGE
            m.startsWith("video/") -> Entry.TYPE_VIDEO
            m.startsWith("audio/") -> Entry.TYPE_AUDIO
            m == "application/pdf" || m.startsWith("text/") ||
                n.endsWith(".doc") || n.endsWith(".docx") || n.endsWith(".xls") ||
                n.endsWith(".xlsx") || n.endsWith(".ppt") || n.endsWith(".pptx") ||
                n.endsWith(".epub") || n.endsWith(".md") || n.endsWith(".txt") -> Entry.TYPE_DOCUMENT
            else -> Entry.TYPE_FILE
        }
    }
}
