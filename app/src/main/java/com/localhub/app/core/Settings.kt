package com.localhub.app.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { DARK, LIGHT, BLACK }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val primaryColor: Int = 0xFF3F6FB5.toInt(),
    val accentColor: Int = 0xFFE0A458.toInt(),
    val backgroundPath: String? = null,
    val backgroundAlpha: Int = 100,
    val backgroundBlur: Int = 0,
    val publicStorage: Boolean = false,
    val safeMode: Boolean = false,
    val floatingOverlay: Boolean = false,
    val backgroundVersion: Int = 0,
)

/** 全局设置，使用 StateFlow 驱动 Compose 重组。任何读写失败都回退到默认值。 */
object SettingsRepository {
    private const val FILE = "hub_settings"
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(AppSettings())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        _state.value = load()
    }

    private fun load(): AppSettings {
        return runCatching {
            AppSettings(
                themeMode = runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", "DARK")!!) }.getOrDefault(ThemeMode.DARK),
                primaryColor = prefs.getInt("primary_color", 0xFF3F6FB5.toInt()),
                accentColor = prefs.getInt("accent_color", 0xFFE0A458.toInt()),
                backgroundPath = prefs.getString("background_path", null),
                backgroundAlpha = prefs.getInt("background_alpha", 100).coerceIn(0, 100),
                backgroundBlur = prefs.getInt("background_blur", 0).coerceIn(0, 25),
                publicStorage = prefs.getBoolean("public_storage", false),
                safeMode = prefs.getBoolean("safe_mode", false),
                floatingOverlay = prefs.getBoolean("floating_overlay", false),
                backgroundVersion = prefs.getInt("background_version", 0),
            )
        }.getOrElse {
            AppLog.w("Settings", "读取设置失败，使用默认值", it)
            AppSettings()
        }
    }

    private fun persist(s: AppSettings) {
        runCatching {
            prefs.edit().apply {
                putString("theme_mode", s.themeMode.name)
                putInt("primary_color", s.primaryColor)
                putInt("accent_color", s.accentColor)
                putString("background_path", s.backgroundPath)
                putInt("background_alpha", s.backgroundAlpha)
                putInt("background_blur", s.backgroundBlur)
                putBoolean("public_storage", s.publicStorage)
                putBoolean("safe_mode", s.safeMode)
                putBoolean("floating_overlay", s.floatingOverlay)
                putInt("background_version", s.backgroundVersion)
            }.apply()
        }.onFailure { AppLog.w("Settings", "保存设置失败", it) }
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_state.value)
        _state.value = next
        persist(next)
    }

    fun setTheme(mode: ThemeMode) = update { it.copy(themeMode = mode) }
    fun setPrimary(color: Color) = update { it.copy(primaryColor = color.toArgb()) }
    fun setAccent(color: Color) = update { it.copy(accentColor = color.toArgb()) }
    fun setBackground(path: String?) = update { it.copy(backgroundPath = path, backgroundVersion = it.backgroundVersion + 1) }
    fun setAlpha(value: Int) = update { it.copy(backgroundAlpha = value.coerceIn(0, 100)) }
    fun setBlur(value: Int) = update { it.copy(backgroundBlur = value.coerceIn(0, 25)) }
    fun setPublicStorage(value: Boolean) = update { it.copy(publicStorage = value) }
    fun setSafeMode(value: Boolean) = update { it.copy(safeMode = value) }
    fun setFloatingOverlay(value: Boolean) = update { it.copy(floatingOverlay = value) }
}
