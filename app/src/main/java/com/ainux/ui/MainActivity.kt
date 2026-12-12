package com.ainux.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.alibaba.android.arouter.launcher.ARouter
import com.ainux.core.Routes
import com.ainux.core.SystemBars
import com.ainux.data.SettingsRepository
import com.ainux.databinding.ActivityMainBinding
import com.ainux.ui.ai.AiFragment
import com.ainux.ui.settings.SettingsFragment
import com.ainux.ui.terminal.TerminalFragment
import com.ainux.ui.theme.ThemeController

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeController.applyColor(this, SettingsRepository.get(this).themeColor.value)
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBars.apply(binding.bottomNav, bottom = true)
        SystemBars.consumeBottom(binding.pager)

        binding.pager.adapter = PagerAdapter()
        binding.pager.isUserInputEnabled = true
        binding.bottomNav.setOnItemSelectedListener { item ->
            val index = when (item.itemId) {
                com.ainux.R.id.tab_terminal -> 0
                com.ainux.R.id.tab_ai -> 1
                else -> 2
            }
            binding.pager.setCurrentItem(index, true)
            true
        }
        binding.pager.registerOnPageChangeCallback(object : androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                binding.bottomNav.selectedItemId = when (position) {
                    0 -> com.ainux.R.id.tab_terminal
                    1 -> com.ainux.R.id.tab_ai
                    else -> com.ainux.R.id.tab_settings
                }
            }
        })

        requestNotificationPermission()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
        }
    }

    private fun fragment(route: String, fallback: () -> Fragment): Fragment =
        runCatching { ARouter.getInstance().build(route).navigation() as? Fragment }.getOrNull() ?: fallback()

    private inner class PagerAdapter : FragmentStateAdapter(this) {
        override fun getItemCount(): Int = 3
        override fun createFragment(position: Int): Fragment = when (position) {
            0 -> fragment(Routes.TERMINAL) { TerminalFragment() }
            1 -> fragment(Routes.AI) { AiFragment() }
            else -> fragment(Routes.SETTINGS) { SettingsFragment() }
        }
    }
}
