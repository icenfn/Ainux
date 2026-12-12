package com.ainux.ui.settings

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.alibaba.android.arouter.launcher.ARouter
import com.ainux.AinuxApp
import com.ainux.BuildConfig
import com.ainux.R
import com.ainux.core.Routes
import com.ainux.core.SystemBars
import com.ainux.data.SettingsRepository
import com.ainux.databinding.FragmentSettingsBinding
import com.ainux.databinding.ItemSettingsCardBinding
import com.ainux.databinding.ItemSettingsRowBinding
import com.ainux.databinding.SheetFontSizeBinding
import com.ainux.databinding.SheetMcpBinding
import com.ainux.linux.DistroCatalog
import com.ainux.mcp.AinuxTools
import com.ainux.ui.theme.ThemeController
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.launch

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var settings: SettingsRepository

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        settings = SettingsRepository.get(requireContext())
        SystemBars.applyToAppBar(binding.toolbar)
        buildRows()
    }

    private fun buildRows() {
        val container = binding.container
        container.removeAllViews()

        sectionHeader(R.string.settings_general)
        card {
            row(R.drawable.ic_terminal, getString(R.string.settings_font_size), getString(R.string.font_size_value, settings.fontSize.value)) {
                showFontSizeSheet()
            }
            switchRow(
                R.drawable.ic_schedule,
                getString(R.string.settings_keep_screen_on),
                settings.keepScreenOn.value
            ) { settings.setKeepScreenOn(it) }
            switchRow(
                R.drawable.ic_auto_awesome,
                getString(R.string.settings_nl),
                settings.naturalLanguage.value
            ) { settings.setNaturalLanguage(it) }
            row(R.drawable.ic_usb, getString(R.string.settings_usb), null) { navigate(Routes.USB) }
        }

        sectionHeader(R.string.settings_ai)
        card {
            row(R.drawable.ic_computer, getString(R.string.settings_mcp_service), mcpSummary()) { showMcpSheet() }
            row(R.drawable.ic_smart_toy, getString(R.string.settings_model_config), null) { navigate(Routes.MODEL_CONFIG) }
        }

        sectionHeader(R.string.settings_theme)
        card {
            row(
                R.drawable.ic_palette,
                getString(R.string.settings_theme_mode),
                ThemeController.modes.firstOrNull { it.first == settings.themeMode.value }?.second
            ) { showThemeModeDialog() }
            val color = ThemeController.colors.getOrNull(settings.themeColor.value)
            row(
                R.drawable.ic_palette,
                getString(R.string.settings_theme_color),
                color?.label,
                dotColor = color?.previewRes
            ) { showThemeColorDialog() }
        }

        sectionHeader(R.string.settings_about)
        card {
            row(R.drawable.ic_info, getString(R.string.settings_version), BuildConfig.VERSION_NAME) { showVersionDialog() }
            row(R.drawable.ic_description, getString(R.string.settings_about_entry), null) { showAboutDialog() }
            row(R.drawable.ic_code, getString(R.string.settings_licenses), null) { navigate(Routes.LICENSE) }
            row(R.drawable.ic_bug, getString(R.string.action_error_log), null) { navigate(Routes.ERROR_LOG) }
        }
    }

    private fun sectionHeader(titleRes: Int) {
        val text = TextView(requireContext())
        text.text = getString(titleRes)
        text.setPadding(dp(32), dp(24), dp(32), dp(8))
        text.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
        text.setTextColor(MaterialColors.getColor(text, com.google.android.material.R.attr.colorPrimary))
        binding.container.addView(text)
    }

    private fun card(block: CardBuilder.() -> Unit) {
        val card = ItemSettingsCardBinding.inflate(layoutInflater, binding.container, false)
        binding.container.addView(card.root)
        CardBuilder(card).block()
    }

    private inner class CardBuilder(private val card: ItemSettingsCardBinding) {

        fun row(iconRes: Int, title: String, value: String?, dotColor: Int? = null, onClick: () -> Unit): ItemSettingsRowBinding {
            val row = ItemSettingsRowBinding.inflate(layoutInflater, card.rows, false)
            row.icon.setImageResource(iconRes)
            row.title.text = title
            if (value.isNullOrBlank()) {
                row.value.visibility = View.GONE
            } else {
                row.value.visibility = View.VISIBLE
                row.value.text = value
            }
            if (dotColor == null) {
                row.dot.visibility = View.GONE
            } else {
                row.dot.visibility = View.VISIBLE
                row.dot.setColorFilter(ContextCompat.getColor(requireContext(), dotColor))
            }
            row.switchWidget.visibility = View.GONE
            row.root.setOnClickListener { onClick() }
            card.rows.addView(row.root)
            return row
        }

        fun switchRow(iconRes: Int, title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
            val row = ItemSettingsRowBinding.inflate(layoutInflater, card.rows, false)
            row.icon.setImageResource(iconRes)
            row.title.text = title
            row.value.visibility = View.GONE
            row.dot.visibility = View.GONE
            row.switchWidget.visibility = View.VISIBLE
            row.switchWidget.isChecked = checked
            row.root.setOnClickListener {
                val next = !row.switchWidget.isChecked
                row.switchWidget.isChecked = next
                onChange(next)
            }
            card.rows.addView(row.root)
        }
    }

    // ---------------------------------------------------------------- sheets and dialogs

    private fun showFontSizeSheet() {
        val sheet = SheetFontSizeBinding.inflate(layoutInflater)
        val dialog = BottomSheetDialog(requireContext())
        dialog.setContentView(sheet.root)
        val current = settings.fontSize.value.toFloat().coerceIn(10f, 24f)
        sheet.slider.value = current
        sheet.value.text = getString(R.string.font_size_value, current.toInt())
        sheet.preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, current)
        sheet.slider.addOnChangeListener { _, value, _ ->
            sheet.value.text = getString(R.string.font_size_value, value.toInt())
            sheet.preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, value)
        }
        sheet.btnCancel.setOnClickListener { dialog.dismiss() }
        sheet.btnSave.setOnClickListener {
            settings.setFontSize(sheet.slider.value.toInt())
            dialog.dismiss()
            buildRows()
        }
        dialog.show()
    }

    private fun showMcpSheet() {
        val sheet = SheetMcpBinding.inflate(layoutInflater)
        val host = AinuxApp.instance.mcpHost
        val dialog = BottomSheetDialog(requireContext())
        dialog.setContentView(sheet.root)

        fun refresh() {
            sheet.status.text = mcpStatus()
            sheet.switchRunning.isChecked = host.running
            sheet.addresses.text = host.addresses().joinToString("\n")
        }

        sheet.port.setText(host.port.toString())
        sheet.switchRunning.setOnCheckedChangeListener { _, checked ->
            viewLifecycleOwner.lifecycleScope.launch {
                if (checked) {
                    val result = host.start(AinuxTools(requireContext()).tools)
                    result.onFailure { toast(it.message ?: getString(R.string.msg_error, "MCP")) }
                } else {
                    host.stop()
                }
                refresh()
            }
        }
        sheet.btnErrorLog.setOnClickListener {
            dialog.dismiss()
            navigate(Routes.ERROR_LOG)
        }
        sheet.btnClose.setOnClickListener { dialog.dismiss() }
        dialog.setOnDismissListener {
            applyPort(sheet.port.text?.toString().orEmpty())
            buildRows()
        }
        refresh()
        dialog.show()
    }

    private fun applyPort(raw: String) {
        val port = raw.trim().toIntOrNull()
        if (port == null || port !in 1024..65535) {
            if (raw.isNotBlank()) toast(getString(R.string.msg_port_invalid))
            return
        }
        if (port == settings.mcpPort.value) return
        settings.setMcpPort(port)
        val host = AinuxApp.instance.mcpHost
        viewLifecycleOwner.lifecycleScope.launch {
            if (host.running) {
                host.stop()
                host.start(AinuxTools(requireContext()).tools)
            }
            toast(getString(R.string.msg_port_applied, port))
        }
    }

    private fun showThemeModeDialog() {
        val container = dialogContainer()
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_theme_mode)
            .setView(container)
            .setNegativeButton(R.string.action_cancel, null)
            .create()
        ThemeController.modes.forEach { (mode, label) ->
            container.addView(optionRow(label, mode == settings.themeMode.value) {
                val activity = requireActivity()
                settings.setThemeMode(mode)
                ThemeController.applyMode(mode)
                dialog.dismiss()
                // The activity no longer declares uiMode in configChanges, so recreate() rebuilds the
                // whole tree with the new night mode instead of leaving stale colours behind.
                if (!activity.isFinishing && !activity.isDestroyed) activity.recreate()
            })
        }
        dialog.show()
    }

    private fun showThemeColorDialog() {
        val container = dialogContainer()
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_theme_color)
            .setView(container)
            .setNegativeButton(R.string.action_cancel, null)
            .create()
        ThemeController.colors.forEachIndexed { index, option ->
            container.addView(optionRow(option.label, index == settings.themeColor.value, option.previewRes) {
                settings.setThemeColor(index)
                dialog.dismiss()
                requireActivity().recreate()
            })
        }
        dialog.show()
    }

    private fun showVersionDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_version_title)
            .setMessage(
                getString(
                    R.string.dialog_version_message,
                    BuildConfig.VERSION_NAME,
                    BuildConfig.VERSION_CODE,
                    android.os.Build.VERSION.RELEASE,
                    DistroCatalog.arch()
                )
            )
            .setPositiveButton(R.string.action_ok, null)
            .show()
    }

    private fun showAboutDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_about_title)
            .setMessage(R.string.dialog_about_message)
            .setPositiveButton(R.string.action_ok, null)
            .show()
    }

    // ---------------------------------------------------------------- helpers

    private fun dialogContainer(): LinearLayout = LinearLayout(requireContext()).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(8), dp(8), dp(8), dp(8))
    }

    /** ESPhub style option row: label on the left, indicator (radio or colour dot) on the right. */
    private fun optionRow(label: String, selected: Boolean, dotColor: Int? = null, onClick: () -> Unit): View {
        val row = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(16), 0, dp(16), 0)
            isClickable = true
            isFocusable = true
            val out = TypedValue()
            context.theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
            setBackgroundResource(out.resourceId)
            setOnClickListener { onClick() }
        }
        val text = TextView(requireContext()).apply {
            this.text = label
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge)
        }
        row.addView(text)
        if (dotColor != null) {
            val dot = View(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(ContextCompat.getColor(requireContext(), dotColor))
                    if (selected) setStroke(dp(3), MaterialColors.getColor(row, com.google.android.material.R.attr.colorPrimary))
                }
            }
            row.addView(dot)
            if (selected) {
                val check = android.widget.ImageView(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginStart = dp(10) }
                    setImageResource(R.drawable.ic_check)
                    setColorFilter(MaterialColors.getColor(row, com.google.android.material.R.attr.colorPrimary))
                }
                row.addView(check)
            }
        } else {
            val radio = RadioButton(requireContext()).apply {
                isChecked = selected
                isClickable = false
                isFocusable = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            row.addView(radio)
        }
        return row
    }

    private fun mcpSummary(): String = getString(R.string.settings_mcp_summary, mcpStatus(), AinuxApp.instance.mcpHost.port)

    private fun mcpStatus(): String {
        val host = AinuxApp.instance.mcpHost
        return when {
            !host.available -> getString(R.string.settings_mcp_unavailable)
            host.running -> getString(R.string.action_enabled)
            else -> getString(R.string.action_stop)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    private fun navigate(route: String) {
        ARouter.getInstance().build(route).navigation()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
