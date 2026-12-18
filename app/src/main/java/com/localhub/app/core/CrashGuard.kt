package com.localhub.app.core

import android.content.Context
import java.lang.Thread.UncaughtExceptionHandler

/** 捕获所有未处理异常：先落盘，再把控制权交回系统默认处理器。 */
object CrashGuard {
    private var installed = false
    private var previous: UncaughtExceptionHandler? = null

    fun install(context: Context) {
        if (installed) return
        installed = true
        previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { AppLog.writeCrash(throwable) }
            runCatching { SettingsRepository.setSafeMode(true) }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
