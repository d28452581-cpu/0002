package com.localhub.app.core

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.localhub.app.MainActivity
import com.localhub.app.R
import com.localhub.app.data.Entry
import com.localhub.app.data.Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object Reminders {
    const val CHANNEL = "hub_reminders"
    const val EXTRA_ID = "entry_id"
    const val EXTRA_TITLE = "entry_title"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(CHANNEL, "提醒", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "本地仓的到点提醒"
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun schedule(context: Context, entry: Entry) {
        val at = entry.reminderAt ?: return
        runCatching {
            ensureChannel(context)
            val am = context.getSystemService(AlarmManager::class.java)
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                putExtra(EXTRA_ID, entry.id)
                putExtra(EXTRA_TITLE, entry.title)
            }
            val pi = PendingIntent.getBroadcast(context, entry.id.toInt(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
            if (canExact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            AppLog.i("Reminder", "已安排提醒 #${entry.id} at=$at exact=$canExact")
        }.onFailure { AppLog.w("Reminder", "安排提醒失败", it) }
    }

    fun cancel(context: Context, id: Long) {
        runCatching {
            val am = context.getSystemService(AlarmManager::class.java)
            val intent = Intent(context, ReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(context, id.toInt(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            am.cancel(pi)
        }
    }

    fun rescheduleAll(context: Context) {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                Repository.list(limit = 1000).filter { it.reminderAt != null && it.reminderAt > System.currentTimeMillis() }
                    .forEach { schedule(context, it) }
            }
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            val id = intent.getLongExtra(Reminders.EXTRA_ID, -1)
            val title = intent.getStringExtra(Reminders.EXTRA_TITLE) ?: "有一条提醒到点了"
            Reminders.ensureChannel(context)
            val open = Intent(context, MainActivity::class.java).apply {
                putExtra("open_entry", id)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(context, id.toInt(), open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = NotificationCompat.Builder(context, Reminders.CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("本地仓提醒")
                .setContentText(title)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.notify(id.toInt().coerceAtLeast(1), notification)
            AppLog.i("Reminder", "提醒触发 #$id $title")
        }.onFailure { AppLog.e("Reminder", "提醒触发失败", it) }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            AppLog.init(context)
            SettingsRepository.init(context)
            Repository.init(context)
            if (!SettingsRepository.state.value.safeMode) Reminders.rescheduleAll(context)
        }
    }
}
