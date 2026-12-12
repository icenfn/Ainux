package com.ainux.ui.theme

import android.app.Activity
import androidx.appcompat.app.AppCompatDelegate
import com.ainux.R
import com.ainux.data.SettingsRepository

/** One of the eight built-in Material You seeds. Blue is the default (index 0). */
data class ThemeColorOption(val key: String, val label: String, val overlayRes: Int, val previewRes: Int)

/**
 * Theme mode + seed colour handling.
 *
 * The palettes themselves are generated offline by tools/gen_theme.py (a port of ESPhub's
 * schemeFor), so a colour switch is a plain ThemeOverlay applied before the content view is
 * inflated - no runtime palette maths and no Compose dependency.
 */
object ThemeController {

    val colors: List<ThemeColorOption> = listOf(
        ThemeColorOption("blue", "蓝色", R.style.ThemeOverlay_Ainux_Blue, R.color.ainux_seed_blue),
        ThemeColorOption("green", "绿色", R.style.ThemeOverlay_Ainux_Green, R.color.ainux_seed_green),
        ThemeColorOption("violet", "紫色", R.style.ThemeOverlay_Ainux_Violet, R.color.ainux_seed_violet),
        ThemeColorOption("pink", "粉色", R.style.ThemeOverlay_Ainux_Pink, R.color.ainux_seed_pink),
        ThemeColorOption("red", "红色", R.style.ThemeOverlay_Ainux_Red, R.color.ainux_seed_red),
        ThemeColorOption("orange", "橙色", R.style.ThemeOverlay_Ainux_Orange, R.color.ainux_seed_orange),
        ThemeColorOption("amber", "琥珀", R.style.ThemeOverlay_Ainux_Amber, R.color.ainux_seed_amber),
        ThemeColorOption("teal", "青色", R.style.ThemeOverlay_Ainux_Teal, R.color.ainux_seed_teal)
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

    fun labelOf(colorIndex: Int): String = (colors.getOrNull(colorIndex) ?: colors.first()).label
}
