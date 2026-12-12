package com.ainux.ui.linux

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.alibaba.android.arouter.facade.annotation.Route
import com.ainux.R
import com.ainux.core.Routes
import com.ainux.core.SystemBars
import com.ainux.data.AinuxDatabase
import com.ainux.data.SettingsRepository
import com.ainux.data.entity.LinuxInstanceEntity
import com.ainux.databinding.ActivityLinuxSettingsBinding
import com.ainux.linux.COMMON_SETTINGS
import com.ainux.linux.DistroCatalog
import com.ainux.linux.DistroSettingField
import com.ainux.linux.LinuxManager
import com.ainux.linux.SettingKind
import com.ainux.ui.theme.ThemeController
import kotlinx.coroutines.launch

@Route(path = Routes.LINUX_SETTINGS)
class LinuxSettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLinuxSettingsBinding
    private lateinit var linux: LinuxManager
    private var instance: LinuxInstanceEntity? = null
    private val inputs = mutableMapOf<String, (String) -> String>()
    private val fields = mutableMapOf<String, View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeController.applyColor(this, SettingsRepository.get(this).themeColor.value)
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding = ActivityLinuxSettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBars.applyToAppBar(binding.toolbar)
        SystemBars.apply(binding.container, bottom = true)
        linux = LinuxManager.get(this)
        binding.toolbar.setNavigationOnClickListener { finish() }

        val id = intent.getLongExtra(Routes.KEY_INSTANCE_ID, -1L)
        if (id <= 0) {
            finish()
            return
        }
        lifecycleScope.launch {
            val entity = AinuxDatabase.get(this@LinuxSettingsActivity).linuxDao().get(id)
            if (entity == null) {
                finish()
                return@launch
            }
            instance = entity
            build(entity)
        }
    }

    private fun build(entity: LinuxInstanceEntity) {
        val container = binding.container
        container.removeAllViews()
        val common = LinuxManager.settingsOf(entity.commonSettings)
        val distroSettings = LinuxManager.settingsOf(entity.distroSettings)
        val distro = DistroCatalog.byId(entity.distroId)

        val name = EditText(this).apply { setText(entity.name) }
        container.addView(labeled(getString(R.string.hint_name), name))
        val note = EditText(this).apply { setText(entity.note) }
        container.addView(labeled(getString(R.string.hint_note), note))

        container.addView(section(getString(R.string.settings_linux_common)))
        COMMON_SETTINGS.forEach { field -> container.addView(fieldView(field, common[field.key] ?: field.defaultValue)) }

        val extras = distro?.extraSettings.orEmpty()
        if (extras.isNotEmpty()) {
            container.addView(section(getString(R.string.settings_linux_distro) + " · " + (distro?.name ?: "")))
            extras.forEach { field -> container.addView(fieldView(field, distroSettings[field.key] ?: field.defaultValue)) }
        }

        val save = com.google.android.material.button.MaterialButton(this).apply {
            text = getString(R.string.action_save)
            setOnClickListener {
                val commonMap: Map<String, String> = COMMON_SETTINGS.associate { field ->
                    field.key to inputs[field.key]?.invoke("").orEmpty()
                }
                val distroMap: Map<String, String> = extras.associate { field ->
                    field.key to inputs[field.key]?.invoke("").orEmpty()
                }
                val commonJson = LinuxManager.toJson(commonMap)
                val distroJson = LinuxManager.toJson(distroMap)
                val current = instance ?: return@setOnClickListener
                lifecycleScope.launch {
                    linux.rename(current, name.text.toString().ifBlank { current.name }, note.text.toString())
                    linux.updateSettings(current, commonJson, distroJson)
                    Toast.makeText(this@LinuxSettingsActivity, R.string.action_save, Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        }
        container.addView(save)
    }

    private fun fieldView(field: DistroSettingField, value: String): View {
        val context = this
        return when (field.kind) {
            SettingKind.TEXT -> {
                val edit = EditText(context).apply {
                    setText(value)
                    minLines = if (field.key == "env_vars") 3 else 1
                }
                inputs[field.key] = { edit.text.toString() }
                labeled(field.label, edit)
            }
            SettingKind.BOOLEAN -> {
                val switch = Switch(context).apply { isChecked = value == "true" }
                inputs[field.key] = { switch.isChecked.toString() }
                labeled(field.label, switch)
            }
            SettingKind.SELECT -> {
                val spinner = Spinner(context)
                spinner.adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, field.options)
                val index = field.options.indexOf(value)
                if (index >= 0) spinner.setSelection(index)
                inputs[field.key] = { spinner.selectedItem?.toString().orEmpty() }
                labeled(field.label, spinner)
            }
        }
    }

    private fun labeled(text: String, view: View): View {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 24, 0, 24)
        }
        layout.addView(TextView(this).apply {
            this.text = text
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
        })
        layout.addView(view)
        fields[text] = view
        return layout
    }

    private fun section(text: String): View = TextView(this).apply {
        this.text = text
        setPadding(0, 48, 0, 16)
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
        setTextColor(com.google.android.material.color.MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary))
    }
}
