package com.localhub.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.localhub.app.core.AppLog
import com.localhub.app.core.SettingsRepository

/**
 * 急救入口：独立进程、原生 View、不依赖 Compose 与主界面。
 * 即使主界面或数据库出问题，这里仍能看日志、复制日志、开安全模式。
 */
class RescueActivity : ComponentActivity() {
    private lateinit var logView: TextView
    private lateinit var safeButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { AppLog.init(this) }
        runCatching { SettingsRepository.init(this) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(18))
            setBackgroundColor(Color.parseColor("#121212"))
        }
        val title = TextView(this).apply {
            text = "本地仓急救"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            gravity = Gravity.START
        }
        val hint = TextView(this).apply {
            text = "这里独立于主界面运行。可查看崩溃与运行日志、复制日志、开启安全模式。"
            setTextColor(Color.parseColor("#B9B9C0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(6), 0, dp(12))
        }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        fun button(label: String, onClick: () -> Unit): Button = Button(this).apply {
            text = label
            textSize = 12f
            setOnClickListener { runCatching { onClick() }.onFailure { toast("操作失败: ${it.message}") } }
            buttons.addView(this, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            })
        }
        button("刷新") { refresh() }
        button("复制日志") { copyLog() }
        button("清空") { AppLog.clear(); refresh(); toast("日志已清空") }
        safeButton = button("安全模式") { toggleSafeMode() }
        val open = Button(this).apply {
            text = "打开主应用"
            textSize = 13f
            setOnClickListener {
                runCatching { startActivity(Intent(this@RescueActivity, MainActivity::class.java)) }
            }
        }
        logView = TextView(this).apply {
            setTextColor(Color.parseColor("#D8D8DE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val scroll = ScrollView(this).apply {
            addView(logView)
            setBackgroundColor(Color.parseColor("#1A1A1D"))
        }
        root.addView(title)
        root.addView(hint)
        root.addView(buttons)
        root.addView(open, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            topMargin = dp(10)
        })
        setContentView(root)
        refresh()
        updateSafeLabel()
    }

    private fun refresh() {
        logView.text = runCatching { AppLog.readAll().takeLast(80_000) }.getOrDefault("暂无日志")
        logView.post { (logView.parent as? ScrollView)?.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    private fun copyLog() {
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("本地仓日志", AppLog.readAll().takeLast(60_000)))
        toast("日志已复制")
    }

    private fun toggleSafeMode() {
        val current = SettingsRepository.state.value.safeMode
        SettingsRepository.setSafeMode(!current)
        updateSafeLabel()
        toast(if (!current) "已开启安全模式，重启主应用生效" else "已关闭安全模式")
    }

    private fun updateSafeLabel() {
        safeButton.text = if (SettingsRepository.state.value.safeMode) "安全模式:开" else "安全模式:关"
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
