package com.localhub.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.localhub.app.data.Repository
import com.localhub.app.data.Taxonomy
import com.localhub.app.data.TaxonomyNode

@Composable
fun CategoriesScreen(onOpenCategory: (String) -> Unit, onBack: () -> Unit) {
    TaxonomyBrowserScreen(
        title = "分类",
        emptyTitle = "还没有分类",
        emptyHint = "编辑任意条目的信息，在分类里填写“工作/合同/2026”即可建立层级",
        icon = Icons.Outlined.Folder,
        load = { Repository.allCategories() },
        onOpen = onOpenCategory,
        onBack = onBack,
    )
}

@Composable
fun TagsScreen(onOpenTag: (String) -> Unit, onBack: () -> Unit) {
    TaxonomyBrowserScreen(
        title = "标签",
        emptyTitle = "还没有标签",
        emptyHint = "编辑条目信息添加标签；标签也能用“项目/合同”这样的层级",
        icon = Icons.Outlined.Label,
        load = { Repository.allTags() },
        onOpen = onOpenTag,
        onBack = onBack,
    )
}

@Composable
private fun TaxonomyBrowserScreen(
    title: String,
    emptyTitle: String,
    emptyHint: String,
    icon: ImageVector,
    load: suspend () -> List<Pair<String, Int>>,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    val version by Repository.version.collectAsState()
    var tree by remember { mutableStateOf<List<TaxonomyNode>>(emptyList()) }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(version) {
        val items = runCatching { load() }.getOrDefault(emptyList())
        tree = Taxonomy.tree(items)
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title, onBack = onBack)
        Text(
            "按层级浏览，点击父节点会包含它下面的全部内容。使用 / 可以继续增加任意层级。",
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
        )
        val rows = flattenTree(tree, expanded)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
            if (tree.isEmpty()) {
                item { EmptyState(emptyTitle, emptyHint) }
            } else {
                items(rows, key = { "${it.depth}:${it.node.path}" }) { row ->
                    TaxonomyRow(
                        row = row,
                        icon = icon,
                        expanded = row.node.path in expanded,
                        onToggle = {
                            expanded = if (row.node.path in expanded) expanded - row.node.path
                            else expanded + row.node.path
                        },
                        onOpen = { onOpen(row.node.path) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TaxonomyRow(
    row: TaxonomyRowData,
    icon: ImageVector,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
) {
    GlassCard(
        Modifier.fillMaxWidth().padding(start = (16 + row.depth * 18).dp, end = 16.dp, top = 3.dp, bottom = 3.dp),
        onClick = onOpen,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (row.hasChildren) {
                Icon(
                    if (expanded) Icons.Outlined.ExpandMore else Icons.Outlined.KeyboardArrowRight,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                    modifier = Modifier.size(22.dp).clickable { onToggle() },
                )
                Spacer(Modifier.width(4.dp))
            } else {
                Spacer(Modifier.size(26.dp))
            }
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(row.node.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                if (row.depth > 0) {
                    Text(
                        Taxonomy.display(row.node.path),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f),
                        maxLines = 1,
                    )
                }
            }
            Text(
                "${row.node.count} 条",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            )
        }
    }
}

private data class TaxonomyRowData(
    val node: TaxonomyNode,
    val depth: Int,
    val hasChildren: Boolean,
)

private fun flattenTree(
    nodes: List<TaxonomyNode>,
    expanded: Set<String>,
    depth: Int = 0,
): List<TaxonomyRowData> = buildList {
    nodes.forEach { node ->
        add(TaxonomyRowData(node, depth, node.children.isNotEmpty()))
        if (node.path in expanded) addAll(flattenTree(node.children, expanded, depth + 1))
    }
}
