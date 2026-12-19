package com.localhub.app.data

/** 分类与标签共用无限层级路径；使用斜杠分段，数据库仍保持纯文本兼容。 */
data class TaxonomyNode(
    val name: String,
    val path: String,
    val count: Int,
    val children: List<TaxonomyNode>,
)

object Taxonomy {
    fun normalizePath(raw: String): String = raw
        .replace('／', '/')
        .replace('⁄', '/')
        .split('/')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("/")

    fun display(path: String): String = normalizePath(path)
        .split('/')
        .filter { it.isNotEmpty() }
        .joinToString(" / ")

    fun matches(path: String, selected: String): Boolean {
        val p = normalizePath(path)
        val s = normalizePath(selected)
        return p.isNotEmpty() && s.isNotEmpty() && (p == s || p.startsWith("$s/"))
    }

    fun normalizeTagList(tags: String): List<String> = tags
        .split(',', '，', '#')
        .map { normalizePath(it) }
        .filter { it.isNotEmpty() }
        .distinct()

    fun tree(items: List<Pair<String, Int>>): List<TaxonomyNode> {
        val root = LinkedHashMap<String, MutableNode>()
        items.forEach { (rawPath, rawCount) ->
            val path = normalizePath(rawPath)
            if (path.isBlank()) return@forEach
            val parts = path.split('/')
            var bucket = root
            var currentPath = ""
            parts.forEachIndexed { index, part ->
                currentPath = if (currentPath.isBlank()) part else "$currentPath/$part"
                val node = bucket.getOrPut(part) { MutableNode(part, currentPath) }
                if (index == parts.lastIndex) node.directCount += rawCount.coerceAtLeast(0)
                bucket = node.children
            }
        }
        return buildNodes(root)
    }

    private fun buildNodes(nodes: Map<String, MutableNode>): List<TaxonomyNode> =
        nodes.values.map { node ->
            val children = buildNodes(node.children)
            TaxonomyNode(
                name = node.name,
                path = node.path,
                count = node.directCount + children.sumOf { it.count },
                children = children,
            )
        }.sortedWith(compareByDescending<TaxonomyNode> { it.count }.thenBy { it.name })

    private class MutableNode(val name: String, val path: String) {
        var directCount: Int = 0
        val children = LinkedHashMap<String, MutableNode>()
    }
}
