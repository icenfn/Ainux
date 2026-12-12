package com.ainux.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Plain (non secret) app settings backed by SharedPreferences and exposed as StateFlows so the
 * UI can react to changes without re-reading the file.
 */
class SettingsRepository private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("ainux_settings", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(prefs.getInt(KEY_THEME_MODE, MODE_SYSTEM))
    val themeMode: StateFlow<Int> = _themeMode.asStateFlow()

    private val _themeColor = MutableStateFlow(prefs.getInt(KEY_THEME_COLOR, 0))
    val themeColor: StateFlow<Int> = _themeColor.asStateFlow()

    private val _ttsAuto = MutableStateFlow(prefs.getBoolean(KEY_TTS_AUTO, false))
    val ttsAuto: StateFlow<Boolean> = _ttsAuto.asStateFlow()

    private val _fontSize = MutableStateFlow(prefs.getInt(KEY_FONT_SIZE, 13))
    val fontSize: StateFlow<Int> = _fontSize.asStateFlow()

    private val _rawMode = MutableStateFlow(prefs.getBoolean(KEY_RAW_MODE, false))
    val rawMode: StateFlow<Boolean> = _rawMode.asStateFlow()

    private val _naturalLanguage = MutableStateFlow(prefs.getBoolean(KEY_NL, false))
    val naturalLanguage: StateFlow<Boolean> = _naturalLanguage.asStateFlow()

    private val _keepScreenOn = MutableStateFlow(prefs.getBoolean(KEY_KEEP_SCREEN_ON, false))
    val keepScreenOn: StateFlow<Boolean> = _keepScreenOn.asStateFlow()

    private val _mcpPort = MutableStateFlow(prefs.getInt(KEY_MCP_PORT, DEFAULT_MCP_PORT))
    val mcpPort: StateFlow<Int> = _mcpPort.asStateFlow()

    private val _mcpAutoStart = MutableStateFlow(prefs.getBoolean(KEY_MCP_AUTO_START, true))
    val mcpAutoStart: StateFlow<Boolean> = _mcpAutoStart.asStateFlow()

    fun setThemeMode(mode: Int) = putInt(KEY_THEME_MODE, mode).also { _themeMode.value = mode }
    fun setThemeColor(index: Int) = putInt(KEY_THEME_COLOR, index).also { _themeColor.value = index }
    fun setTtsAuto(value: Boolean) = putBool(KEY_TTS_AUTO, value).also { _ttsAuto.value = value }
    fun setFontSize(size: Int) = putInt(KEY_FONT_SIZE, size).also { _fontSize.value = size }
    fun setRawMode(value: Boolean) = putBool(KEY_RAW_MODE, value).also { _rawMode.value = value }
    fun setNaturalLanguage(value: Boolean) = putBool(KEY_NL, value).also { _naturalLanguage.value = value }
    fun setKeepScreenOn(value: Boolean) = putBool(KEY_KEEP_SCREEN_ON, value).also { _keepScreenOn.value = value }
    fun setMcpPort(port: Int) = putInt(KEY_MCP_PORT, port).also { _mcpPort.value = port }
    fun setMcpAutoStart(value: Boolean) = putBool(KEY_MCP_AUTO_START, value).also { _mcpAutoStart.value = value }

    private fun putInt(key: String, value: Int) = prefs.edit().putInt(key, value).apply()
    private fun putBool(key: String, value: Boolean) = prefs.edit().putBoolean(key, value).apply()

    companion object {
        const val MODE_SYSTEM = 0
        const val MODE_LIGHT = 1
        const val MODE_DARK = 2

        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_THEME_COLOR = "theme_color"
        private const val KEY_TTS_AUTO = "tts_auto"
        private const val KEY_FONT_SIZE = "font_size"
        private const val KEY_RAW_MODE = "raw_mode"
        private const val KEY_NL = "natural_language"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val KEY_MCP_PORT = "mcp_port"
        private const val KEY_MCP_AUTO_START = "mcp_auto_start"

        /** Default port of the built-in MCP server (Streamable HTTP at /mcp, no authentication). */
        const val DEFAULT_MCP_PORT = 8585

        @Volatile
        private var instance: SettingsRepository? = null

        fun get(context: Context): SettingsRepository =
            instance ?: synchronized(this) {
                instance ?: SettingsRepository(context.applicationContext).also { instance = it }
            }
    }
}
