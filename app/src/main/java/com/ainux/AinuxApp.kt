package com.ainux

import android.app.Application
import com.alibaba.android.arouter.BuildConfig as ArouterBuildConfig
import com.alibaba.android.arouter.launcher.ARouter
import com.ainux.data.AinuxDatabase
import com.ainux.data.SecurePrefs
import com.ainux.data.SettingsRepository
import com.ainux.mcp.McpHostProvider
import com.ainux.ui.theme.ThemeController

class AinuxApp : Application() {

    lateinit var database: AinuxDatabase
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this

        if (BuildConfig.DEBUG) {
            ARouter.openLog()
            ARouter.openDebug()
        }
        ARouter.init(this)

        val settings = SettingsRepository.get(this)
        ThemeController.applyMode(settings.themeMode.value)

        database = AinuxDatabase.get(this)
        SecurePrefs.get(this)

        // The MCP server is only started on demand (AI page / settings) because it binds a port.
    }

    val mcpHost by lazy { McpHostProvider.create(this) }

    companion object {
        lateinit var instance: AinuxApp
            private set
    }
}
