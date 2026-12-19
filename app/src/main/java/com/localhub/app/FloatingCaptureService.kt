package com.localhub.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import com.localhub.app.core.AppLog

/**
 * 悬浮入口只做导航，不偷偷读屏或抓取内容。需要用户在系统设置里授予“显示在其他应用上层”。
 * 服务用前台通知保活；通知可以关闭悬浮入口。
 */
class FloatingCaptureService : Service() {
    private var windowManager: WindowManager? = null
    private var bubble: View? = null
    private var params: WindowManager.LayoutParams? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundSafely()
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (bubble == null) showBubble()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        removeBubble()
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    private fun showBubble() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "还没有叠加显示权限", Toast.LENGTH_SHORT).show()
            stopSelf()
            return
        }
        runCatching {
            val wm = getSystemService(WindowManager::class.java)
            val size = (56 * resources.displayMetrics.density).toInt()
            val view = TextView(this).apply {
                text = "粮"
                setTextColor(Color.parseColor("#F7E7C4"))
                textSize = 20f
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#1D3444"))
                    setStroke((2 * resources.displayMetrics.density).toInt(), Color.parseColor("#E8C27C"))
                }
                setOnClickListener {
                    runCatching {
                        startActivity(Intent(this@FloatingCaptureService, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        })
                    }.onFailure { AppLog.w("Overlay", "打开主界面失败", it) }
                }
                setOnLongClickListener {
                    Toast.makeText(this@FloatingCaptureService, "拖动小球可移动；在通知里可关闭", Toast.LENGTH_SHORT).show()
                    true
                }
            }
            val lp = WindowManager.LayoutParams(
                size,
                size,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                else WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = (14 * resources.displayMetrics.density).toInt()
                y = (180 * resources.displayMetrics.density).toInt()
            }
            var startX = 0
            var startY = 0
            var touchX = 0f
            var touchY = 0f
            view.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = lp.x
                        startY = lp.y
                        touchX = event.rawX
                        touchY = event.rawY
                        false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        lp.x = startX - (event.rawX - touchX).toInt()
                        lp.y = startY + (event.rawY - touchY).toInt()
                        runCatching { wm.updateViewLayout(view, lp) }
                        true
                    }
                    else -> false
                }
            }
            wm.addView(view, lp)
            windowManager = wm
            params = lp
            bubble = view
        }.onFailure {
            AppLog.w("Overlay", "添加悬浮入口失败", it)
            Toast.makeText(this, "悬浮入口显示失败", Toast.LENGTH_SHORT).show()
            stopSelf()
        }
    }

    private fun removeBubble() {
        val view = bubble ?: return
        runCatching { windowManager?.removeView(view) }
        bubble = null
        windowManager = null
        params = null
    }

    private fun startForegroundSafely() {
        runCatching {
            val manager = getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL, "悬浮入口", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "保持悬浮入口可用"
                        setShowBadge(false)
                    }
                )
            }
            val open = PendingIntent.getActivity(
                this,
                1,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val stop = PendingIntent.getService(
                this,
                2,
                Intent(this, FloatingCaptureService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_menu_add)
                .setContentTitle("粮仓悬浮入口")
                .setContentText("点小球回到粮仓；可从这里关闭悬浮入口")
                .setContentIntent(open)
                .addAction(Notification.Action.Builder(null, "关闭", stop).build())
                .setOngoing(true)
                .build()
            startForeground(NOTIFICATION_ID, notification)
        }.onFailure { AppLog.w("Overlay", "前台通知启动失败，尝试普通悬浮服务", it) }
    }

    companion object {
        private const val CHANNEL = "hub_overlay"
        private const val NOTIFICATION_ID = 4402
        const val ACTION_STOP = "com.localhub.app.overlay.STOP"

        fun start(context: Context) {
            runCatching {
                context.startForegroundService(Intent(context, FloatingCaptureService::class.java))
            }.onFailure { AppLog.w("Overlay", "启动悬浮入口失败", it) }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FloatingCaptureService::class.java))
            }.onFailure { AppLog.w("Overlay", "停止悬浮入口失败", it) }
        }
    }
}
