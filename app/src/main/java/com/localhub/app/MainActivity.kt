package com.localhub.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.localhub.app.core.AppLog
import com.localhub.app.core.PrivacyManager
import com.localhub.app.core.SettingsRepository
import com.localhub.app.core.ThemeMode
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import com.localhub.app.ui.BackgroundContainer
import com.localhub.app.ui.CapabilitiesScreen
import com.localhub.app.ui.CategoriesScreen
import com.localhub.app.ui.CollectionsScreen
import com.localhub.app.ui.DetailScreen
import com.localhub.app.ui.EntryInfoScreen
import com.localhub.app.ui.HomeScreen
import com.localhub.app.ui.HubTheme
import com.localhub.app.ui.ImageViewerScreen
import com.localhub.app.ui.LibraryScreen
import com.localhub.app.ui.LogsScreen
import com.localhub.app.ui.NoteEditorScreen
import com.localhub.app.ui.NotesScreen
import com.localhub.app.ui.PlayerScreen
import com.localhub.app.ui.PrivacyScreen
import com.localhub.app.ui.ReaderScreen
import com.localhub.app.ui.RecordScreen
import com.localhub.app.ui.RemindersScreen
import com.localhub.app.ui.SafeContent
import com.localhub.app.ui.SearchScreen
import com.localhub.app.ui.SettingsScreen
import com.localhub.app.ui.StatusScreen
import com.localhub.app.ui.TagsScreen
import com.localhub.app.ui.TimelineScreen
import com.localhub.app.ui.ToolsScreen
import com.localhub.app.ui.TrashScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val entryToOpen = MutableStateFlow<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        askNotificationPermission()
        handleIntent(intent)
        setContent {
            val settings by SettingsRepository.state.collectAsState()
            HubTheme(settings) {
                BackgroundContainer(settings) {
                    HubRoot(
                        entryToOpen = entryToOpen,
                        onConsumed = { entryToOpen.value = null },
                        onExit = { finish() },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            runCatching { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001) }
        }
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val openId = intent.getLongExtra("open_entry", -1L)
        if (openId > 0) { entryToOpen.value = openId; return }
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                if (!text.isNullOrBlank()) {
                    lifecycleScope.launch {
                        val id = Repository.importSharedText(text, intent.getStringExtra(Intent.EXTRA_SUBJECT))
                        if (id > 0) entryToOpen.value = id
                    }
                } else {
                    val uri = getStream(intent)
                    if (uri != null) lifecycleScope.launch {
                        val result = Repository.importSharedFile(uri)
                        if (result.id > 0) entryToOpen.value = result.id
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = getStreams(intent)
                if (uris.isNotEmpty()) lifecycleScope.launch {
                    var first = -1L
                    uris.forEach { uri ->
                        val r = Repository.importSharedFile(uri)
                        if (first <= 0 && r.id > 0) first = r.id
                    }
                    if (first > 0) entryToOpen.value = first
                }
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                if (uri != null) lifecycleScope.launch {
                    val result = Repository.importSharedFile(uri)
                    if (result.id > 0) entryToOpen.value = result.id
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getStream(intent: Intent): Uri? = intent.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun getStreams(intent: Intent): List<Uri> =
        intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.filterNotNull() ?: emptyList()
}

sealed interface Screen {
    data object Home : Screen
    data class Search(val tag: String? = null) : Screen
    data class Library(val type: String? = null, val category: String? = null) : Screen
    data object Notes : Screen
    data object Tools : Screen
    data object Collections : Screen
    data object Settings : Screen
    data class Editor(val id: Long?) : Screen
    data class Detail(val id: Long) : Screen
    data class Info(val id: Long) : Screen
    data class Player(val id: Long) : Screen
    data class Viewer(val id: Long) : Screen
    data class Reader(val id: Long) : Screen
    data object Record : Screen
    data object Status : Screen
    data object Capabilities : Screen
    data object Logs : Screen
    data object Tags : Screen
    data object Categories : Screen
    data object Timeline : Screen
    data object Trash : Screen
    data object Reminders : Screen
    data object Privacy : Screen
}

@Composable
private fun HubRoot(entryToOpen: MutableStateFlow<Long?>, onConsumed: () -> Unit, onExit: () -> Unit) {
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    val current = stack.last()
    val settingsListState = rememberLazyListState()
    val openId by entryToOpen.collectAsState()
    val view = LocalView.current
    val settings by SettingsRepository.state.collectAsState()

    LaunchedEffect(openId) {
        val id = openId
        if (id != null) {
            val entry = runCatching { Repository.get(id) }.getOrNull()
            // 外部显式 Intent 不能绕过 PIN 直接打开隐私条目。
            if (entry != null && (!entry.isPrivate || PrivacyManager.isUnlocked())) {
                stack.add(Screen.Detail(id))
            }
            onConsumed()
        }
    }

    LaunchedEffect(settings.themeMode) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        val light = settings.themeMode == ThemeMode.LIGHT
        runCatching {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
    }

    fun push(screen: Screen) {
        if (stack.lastOrNull() != screen) stack.add(screen)
    }
    fun pop() {
        if (stack.size > 1) {
            if (stack.last() is Screen.Privacy) PrivacyManager.lock()
            stack.removeAt(stack.lastIndex)
        }
    }
    fun goRoot(screen: Screen) {
        stack.clear(); stack.add(screen)
    }

    BackHandler(enabled = stack.size > 1 || current != Screen.Home) {
        if (stack.size > 1) pop() else goRoot(Screen.Home)
    }

    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = {
            if (stack.size == 1) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), tonalElevation = 0.dp) {
                    val roots = listOf(
                        Triple(Screen.Library(), "资料", Icons.Outlined.Folder),
                        Triple(Screen.Search(), "搜索", Icons.Outlined.Search),
                        Triple(Screen.Home, "首页", Icons.Outlined.Home),
                        Triple(Screen.Tools, "功能", Icons.Outlined.Apps),
                        Triple(Screen.Settings, "设置", Icons.Outlined.Settings),
                    )
                    roots.forEach { (screen, label, icon) ->
                        val selected = when (screen) {
                            is Screen.Library -> current is Screen.Library
                            is Screen.Search -> current is Screen.Search
                            else -> current == screen
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { if (!selected) goRoot(screen) },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (current) {
                Screen.Home -> SafeContent("home") {
                    HomeScreen(
                        onOpenEntry = { push(Screen.Detail(it)) },
                        onOpenSearch = { push(Screen.Search()) },
                        onOpenTools = { goRoot(Screen.Tools) },
                    )
                }
                is Screen.Search -> SafeContent("search") {
                    SearchScreen(onOpenEntry = { push(Screen.Detail(it)) }, onBack = if (stack.size > 1) ({ pop() }) else null,
                        initialTag = current.tag)
                }
                is Screen.Library -> SafeContent("library") {
                    LibraryScreen(
                        initialType = current.type,
                        initialCategory = current.category,
                        onOpenEntry = { push(Screen.Detail(it)) },
                        onBack = if (stack.size > 1) ({ pop() }) else null,
                    )
                }
                Screen.Notes -> SafeContent("notes") {
                    NotesScreen(
                        onOpenEntry = { push(Screen.Detail(it)) },
                        onNewNote = { push(Screen.Editor(null)) },
                        onBack = if (stack.size > 1) ({ pop() }) else null,
                    )
                }
                Screen.Tools -> SafeContent("tools") {
                    ToolsScreen(
                        onNewNote = { push(Screen.Editor(null)) },
                        onOpenNotes = { push(Screen.Notes) },
                        onOpenLibrary = { push(Screen.Library(it)) },
                        onRecord = { push(Screen.Record) },
                        onOpenCategories = { push(Screen.Categories) },
                        onOpenTags = { push(Screen.Tags) },
                        onOpenTimeline = { push(Screen.Timeline) },
                        onOpenCollections = { push(Screen.Collections) },
                        onOpenTrash = { push(Screen.Trash) },
                        onOpenReminders = { push(Screen.Reminders) },
                        onOpenStatus = { push(Screen.Status) },
                    )
                }
                Screen.Settings -> SafeContent("settings") {
                    SettingsScreen(
                        onOpenStatus = { push(Screen.Status) },
                        onOpenCapabilities = { push(Screen.Capabilities) },
                        onOpenLogs = { push(Screen.Logs) },
                        onOpenPrivacy = { push(Screen.Privacy) },
                        onBack = if (stack.size > 1) ({ pop() }) else null,
                        listState = settingsListState,
                    )
                }
                is Screen.Editor -> SafeContent("editor") {
                    NoteEditorScreen(entryId = current.id, onBack = { pop() })
                }
                is Screen.Detail -> SafeContent("detail") {
                    DetailScreen(
                        entryId = current.id,
                        onBack = { pop() },
                        onEdit = { push(Screen.Editor(it)) },
                        onEditInfo = { push(Screen.Info(it)) },
                        onPlay = { push(Screen.Player(it)) },
                        onViewImage = { push(Screen.Viewer(it)) },
                        onOpenEntry = { push(Screen.Detail(it)) },
                        onRead = { push(Screen.Reader(it)) },
                    )
                }
                is Screen.Info -> SafeContent("entry-info") {
                    EntryInfoScreen(entryId = current.id, onBack = { pop() })
                }
                is Screen.Player -> SafeContent("player") { PlayerScreen(current.id) { pop() } }
                is Screen.Viewer -> SafeContent("viewer") { ImageViewerScreen(current.id) { pop() } }
                is Screen.Reader -> SafeContent("reader") { ReaderScreen(current.id) { pop() } }
                Screen.Record -> SafeContent("record") {
                    RecordScreen(onOpenEntry = { push(Screen.Detail(it)) }, onBack = { pop() })
                }
                Screen.Status -> SafeContent("status") {
                    StatusScreen(onBack = { pop() }, onOpenCapabilities = { push(Screen.Capabilities) }, onOpenLogs = { push(Screen.Logs) })
                }
                Screen.Capabilities -> SafeContent("capabilities") { CapabilitiesScreen { pop() } }
                Screen.Logs -> SafeContent("logs") { LogsScreen { pop() } }
                Screen.Tags -> SafeContent("tags") { TagsScreen(onOpenTag = { tag -> push(Screen.Search(tag)) }, onBack = { pop() }) }
                Screen.Categories -> SafeContent("categories") {
                    CategoriesScreen(onOpenCategory = { category -> push(Screen.Library(category = category)) }, onBack = { pop() })
                }
                Screen.Collections -> SafeContent("collections") {
                    CollectionsScreen(onOpenEntry = { push(Screen.Detail(it)) }, onBack = { pop() })
                }
                Screen.Timeline -> SafeContent("timeline") { TimelineScreen(onOpenEntry = { push(Screen.Detail(it)) }, onBack = { pop() }) }
                Screen.Trash -> SafeContent("trash") { TrashScreen(onOpenEntry = { push(Screen.Detail(it)) }, onBack = { pop() }) }
                Screen.Reminders -> SafeContent("reminders") { RemindersScreen(onOpenEntry = { push(Screen.Detail(it)) }, onBack = { pop() }) }
                Screen.Privacy -> SafeContent("privacy") { PrivacyScreen(onOpenEntry = { push(Screen.Detail(it)) }, onBack = { pop() }) }
            }
        }
    }
}
