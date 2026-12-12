package com.ainux

import android.app.Application
import com.alibaba.android.arouter.launcher.ARouter
import com.ainux.core.diagnostics.ErrorLogStore
import com.ainux.core.diagnostics.LogLevel
import com.ainux.data.AinuxDatabase
import com.ainux.data.SecurePrefs
import com.ainux.data.SettingsRepository
import com.ainux.mcp.AinuxTools
import com.ainux.mcp.McpHostProvider
import com.ainux.ui.theme.ThemeController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AinuxApp : Application() {

    lateinit var database: AinuxDatabase
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        instance = this

        // First: crashes of every later step must still land in the error log.
        ErrorLogStore.install(this)

        if (BuildConfig.DEBUG) {
            ARouter.openLog()
            ARouter.openDebug()
        }
        ARouter.init(this)

        val settings = SettingsRepository.get(this)
        ThemeController.applyMode(settings.themeMode.value)

        database = AinuxDatabase.get(this)
        SecurePrefs.get(this)

        // The MCP server starts by default on the configured port (8585) and is reachable without
        // a token; the settings sheet can stop it or change the port.
        if (settings.mcpAutoStart.value) {
            scope.launch {
                runCatching { mcpHost.start(AinuxTools(this@AinuxApp).tools) }
                    .onFailure { error ->
                        ErrorLogStore.log(this@AinuxApp, LogLevel.Error, "MCP 服务自动启动", error.message ?: "启动失败", error)
                    }
            }
        }
    }

    val mcpHost by lazy { McpHostProvider.create(this) }

    companion object {
        lateinit var instance: AinuxApp
            private set
    }
}
