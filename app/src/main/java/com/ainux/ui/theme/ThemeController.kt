package com.ainux.ui.theme

import android.app.Activity
import androidx.appcompat.app.AppCompatDelegate
import com.ainux.R
import com.ainux.data.SettingsRepository

/** Eight built-in Material You colour seeds. Blue is the default (index 0). */
data class ThemeColorOption(val key: String, val label: String, val overlayRes: Int, val preview: Int)

object ThemeController {

    val colors: List<ThemeColorOption> = listOf(
        ThemeColorOption("blue", "蓝色", R.style.ThemeOverlay_Ainux_Blue, R.color.ainux_blue),
        ThemeColorOption("green", "绿色", R.style.ThemeOverlay_Ainux_Green, R.color.ainux_green),
        ThemeColorOption("purple", "紫色", R.style.ThemeOverlay_Ainux_Purple, R.color.ainux_purple),
        ThemeColorOption("orange", "橙色", R.style.ThemeOverlay_Ainux_Orange, R.color.ainux_orange),
        ThemeColorOption("red", "红色", R.style.ThemeOverlay_Ainux_Red, R.color.ainux_red),
        ThemeColorOption("teal", "青色", R.style.ThemeOverlay_Ainux_Teal, R.color.ainux_teal),
        ThemeColorOption("pink", "粉色", R.style.ThemeOverlay_Ainux_Pink, R.color.ainux_pink),
        ThemeColorOption("yellow", "黄色", R.style.ThemeOverlay_Ainux_Yellow, R.color.ainux_yellow)
    )

    val modes: List<Pair<Int, String>> = listOf(
        SettingsRepository.MODE_SYSTEM to "跟随系统",
        SettingsRepository.MODE_LIGHT to "浅色",
        SettingsRepository.MODE_DARK to "暗色"
    )

    fun applyMode(mode: Int) {
        AppCompatDelegate.setDefaultNightMode(
            when (mode) {
                SettingsRepository.MODE_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                SettingsRepository.MODE_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    /** Must be called before the activity content view is inflated. */
    fun applyColor(activity: Activity, colorIndex: Int) {
        val option = colors.getOrNull(colorIndex) ?: colors.first()
        activity.theme.applyStyle(option.overlayRes, true)
    }
}
