package com.localhub.app

import android.app.Application
import com.localhub.app.core.AppLog
import com.localhub.app.core.CrashGuard
import com.localhub.app.core.ModuleCatalog
import com.localhub.app.core.PrivacyManager
import com.localhub.app.core.Reminders
import com.localhub.app.core.SettingsRepository
import com.localhub.app.data.Repository

class HubApp : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { AppLog.init(this) }
        runCatching { SettingsRepository.init(this) }
        runCatching { PrivacyManager.init(this) }
        runCatching { CrashGuard.install(this) }
        runCatching { Repository.init(this) }
        runCatching { ModuleCatalog.install(this) }
        runCatching { Reminders.ensureChannel(this) }
        AppLog.i("App", "本地仓启动完成")
    }
}
