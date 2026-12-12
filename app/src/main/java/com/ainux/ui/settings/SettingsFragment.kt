package com.ainux.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.alibaba.android.arouter.launcher.ARouter
import com.ainux.AinuxApp
import com.ainux.BuildConfig
import com.ainux.R
import com.ainux.core.Routes
import com.ainux.data.SettingsRepository
import com.ainux.databinding.FragmentSettingsBinding
import com.ainux.databinding.ItemSettingsRowBinding
import com.ainux.mcp.AinuxTools
import com.ainux.ui.theme.ThemeController
import kotlinx.coroutines.launch

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var settings: SettingsRepository
    private lateinit var mcpRow: ItemSettingsRowBinding

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        settings = SettingsRepository.get(requireContext())
        buildRows()
    }

    private fun buildRows() {
        val container = binding.container
        container.removeAllViews()

        section(R.string.settings_general)
        row(R.drawable.ic_terminal, getString(R.string.settings_font_size), "${settings.fontSize.value} sp") {
            val sizes = intArrayOf(11, 13, 15, 17)
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.settings_font_size)
                .setSingleChoiceItems(sizes.map { "$it sp" }.toTypedArray(), sizes.indexOf(settings.fontSize.value)) { dialog, which ->
                    settings.setFontSize(sizes[which])
                    dialog.dismiss()
                    buildRows()
                }
                .show()
        }
        row(R.drawable.ic_schedule, getString(R.string.settings_keep_screen_on), onOff(settings.keepScreenOn.value)) {
            settings.setKeepScreenOn(!settings.keepScreenOn.value)
            buildRows()
        }
        row(R.drawable.ic_auto_awesome, getString(R.string.settings_nl), onOff(settings.naturalLanguage.value)) {
            settings.setNaturalLanguage(!settings.naturalLanguage.value)
            buildRows()
        }
        row(R.drawable.ic_usb, getString(R.string.settings_usb), null) { navigate(Routes.USB) }

        section(R.string.settings_ai)
        row(R.drawable.ic_link, getString(R.string.settings_mcp_address), mcpAddress()) {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.settings_mcp_address)
                .setMessage(mcpAddress())
                .setPositiveButton(R.string.action_ok, null)
                .show()
        }
        mcpRow = row(R.drawable.ic_computer, getString(R.string.settings_start_mcp), mcpStatus()) { toggleMcp() }
        row(R.drawable.ic_smart_toy, getString(R.string.settings_model_config), null) { navigate(Routes.MODEL_CONFIG) }

        section(R.string.settings_theme)
        row(R.drawable.ic_palette, getString(R.string.settings_theme_mode), ThemeController.modes
            .firstOrNull { it.first == settings.themeMode.value }?.second) {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.settings_theme_mode)
                .setSingleChoiceItems(ThemeController.modes.map { it.second }.toTypedArray(), settings.themeMode.value) { dialog, which ->
                    settings.setThemeMode(ThemeController.modes[which].first)
                    ThemeController.applyMode(ThemeController.modes[which].first)
                    dialog.dismiss()
                    buildRows()
                }
                .show()
        }
        row(R.drawable.ic_palette, getString(R.string.settings_theme_color), ThemeController.colors
            .getOrNull(settings.themeColor.value)?.label) {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.settings_theme_color)
                .setSingleChoiceItems(ThemeController.colors.map { it.label }.toTypedArray(), settings.themeColor.value) { dialog, which ->
                    settings.setThemeColor(which)
                    dialog.dismiss()
                    requireActivity().recreate()
                }
                .show()
        }

        section(R.string.settings_about)
        row(R.drawable.ic_info, getString(R.string.settings_version), BuildConfig.VERSION_NAME) {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.dialog_version_title)
                .setMessage(
                    getString(
                        R.string.dialog_version_message,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE,
                        android.os.Build.VERSION.RELEASE,
                        com.ainux.linux.DistroCatalog.arch()
                    )
                )
                .setPositiveButton(R.string.action_ok, null)
                .show()
        }
        row(R.drawable.ic_description, getString(R.string.settings_about_entry), null) {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.dialog_about_title)
                .setMessage(R.string.dialog_about_message)
                .setPositiveButton(R.string.action_ok, null)
                .show()
        }
        row(R.drawable.ic_code, getString(R.string.settings_licenses), null) { navigate(Routes.LICENSE) }
    }

    private fun section(titleRes: Int) {
        val text = android.widget.TextView(requireContext())
        text.text = getString(titleRes)
        text.setPadding(32, 40, 32, 8)
        text.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
        text.setTextColor(com.google.android.material.color.MaterialColors.getColor(text, com.google.android.material.R.attr.colorPrimary))
        binding.container.addView(text)
    }

    private fun row(iconRes: Int, title: String, value: String?, onClick: () -> Unit): ItemSettingsRowBinding {
        val row = ItemSettingsRowBinding.inflate(layoutInflater, binding.container, false)
        row.icon.setImageResource(iconRes)
        row.title.text = title
        if (value.isNullOrBlank()) {
            row.value.visibility = View.GONE
        } else {
            row.value.visibility = View.VISIBLE
            row.value.text = value
        }
        row.root.setOnClickListener { onClick() }
        binding.container.addView(row.root)
        return row
    }

    private fun mcpAddress(): String =
        AinuxApp.instance.mcpHost.address ?: "http://<设备IP>:8080/mcp"

    private fun mcpStatus(): String {
        val host = AinuxApp.instance.mcpHost
        return when {
            !host.available -> getString(R.string.settings_mcp_unavailable)
            host.running -> getString(R.string.action_enabled)
            else -> getString(R.string.action_stop)
        }
    }

    private fun toggleMcp() {
        val host = AinuxApp.instance.mcpHost
        if (!host.available) {
            Toast.makeText(requireContext(), R.string.settings_mcp_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            if (host.running) {
                host.stop()
            } else {
                val result = host.start(AinuxTools(requireContext()).tools)
                result.onFailure { Toast.makeText(requireContext(), it.message, Toast.LENGTH_LONG).show() }
            }
            mcpRow.value.text = mcpStatus()
        }
    }

    private fun onOff(value: Boolean): String = if (value) "开" else "关"

    private fun navigate(route: String) {
        ARouter.getInstance().build(route).navigation()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
