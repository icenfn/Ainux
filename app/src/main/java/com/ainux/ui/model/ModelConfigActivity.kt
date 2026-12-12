package com.ainux.ui.model

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.alibaba.android.arouter.facade.annotation.Route
import com.ainux.R
import com.ainux.ai.LlmClient
import com.ainux.ai.ModelListKind
import com.ainux.ai.ModelProvider
import com.ainux.core.Routes
import com.ainux.core.SystemBars
import com.ainux.data.AinuxDatabase
import com.ainux.data.SecurePrefs
import com.ainux.data.SettingsRepository
import com.ainux.data.entity.ModelConfigEntity
import com.ainux.databinding.ActivityModelConfigBinding
import com.ainux.databinding.DialogModelConfigBinding
import com.ainux.databinding.ItemModelConfigBinding
import com.ainux.ui.theme.ThemeController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

@Route(path = Routes.MODEL_CONFIG)
class ModelConfigActivity : AppCompatActivity() {

    private lateinit var binding: ActivityModelConfigBinding
    private val db by lazy { AinuxDatabase.get(this) }
    private val secure by lazy { SecurePrefs.get(this) }
    private val llm = LlmClient()
    private val adapter = Adapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeController.applyColor(this, SettingsRepository.get(this).themeColor.value)
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding = ActivityModelConfigBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBars.applyToAppBar(binding.toolbar)
        SystemBars.apply(binding.list, bottom = true)
        SystemBars.applyMargin(binding.btnAdd, bottom = true)
        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
        binding.btnAdd.setOnClickListener { showDialog(null) }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                db.modelConfigDao().observeAll().collect { adapter.submit(it) }
            }
        }
    }

    private fun showDialog(existing: ModelConfigEntity?) {
        val dialogBinding = DialogModelConfigBinding.inflate(layoutInflater)
        val providers = ModelProvider.all
        var picked = existing?.let { ModelProvider.of(it.provider) } ?: providers.first()

        dialogBinding.provider.adapter =
            ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, providers.map { it.displayLabel })
        dialogBinding.provider.setSelection(providers.indexOf(picked).coerceAtLeast(0))

        val modelAdapter = ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, mutableListOf())
        dialogBinding.model.setAdapter(modelAdapter)

        existing?.let {
            dialogBinding.name.setText(it.name)
            dialogBinding.baseUrl.setText(it.baseUrl)
            dialogBinding.apiKey.setText(secure.apiKey(it.id))
            dialogBinding.model.setText(it.modelName, false)
        }

        // A new configuration starts with the provider name, the same value used when it is left blank.
        if (existing == null) dialogBinding.name.setText(picked.label)

        fun applyProvider(provider: ModelProvider, overwriteBaseUrl: Boolean) {
            picked = provider
            dialogBinding.providerNote.visibility = if (provider.available) View.GONE else View.VISIBLE
            dialogBinding.providerNote.text = provider.note
            dialogBinding.keyLayout.hint = provider.keyLabel
            dialogBinding.modelLayout.hint = provider.modelLabel
            val manual = provider.listKind == ModelListKind.NONE
            dialogBinding.modelHint.visibility = if (manual) View.VISIBLE else View.GONE
            dialogBinding.btnFetchModels.visibility = if (manual) View.GONE else View.VISIBLE
            if (overwriteBaseUrl) dialogBinding.baseUrl.setText(provider.defaultBaseUrl)
        }
        applyProvider(picked, existing == null)

        dialogBinding.provider.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val provider = providers[position]
                if (provider.id == picked.id) return
                applyProvider(provider, true)
                if (existing == null) {
                    val current = dialogBinding.name.text?.toString().orEmpty()
                    if (current.isBlank() || providers.any { it.label == current }) {
                        dialogBinding.name.setText(provider.label)
                    }
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        dialogBinding.btnFetchModels.setOnClickListener {
            val provider = picked
            val baseUrl = dialogBinding.baseUrl.text?.toString()?.trim().orEmpty()
            val key = dialogBinding.apiKey.text?.toString().orEmpty()
            if (baseUrl.isBlank()) {
                toast(R.string.msg_fill_base_url)
                return@setOnClickListener
            }
            if (provider.requiresKey && key.isBlank()) {
                toast(R.string.msg_fill_api_key)
                return@setOnClickListener
            }
            dialogBinding.btnFetchModels.isEnabled = false
            lifecycleScope.launch {
                llm.listModels(provider, baseUrl, key)
                    .onSuccess { models ->
                        dialogBinding.btnFetchModels.isEnabled = true
                        if (models.isEmpty()) {
                            toast(R.string.msg_no_models)
                        } else {
                            modelAdapter.clear()
                            modelAdapter.addAll(models)
                            dialogBinding.model.setText(models.first(), false)
                            dialogBinding.model.showDropDown()
                        }
                    }
                    .onFailure {
                        dialogBinding.btnFetchModels.isEnabled = true
                        Toast.makeText(this@ModelConfigActivity, it.message, Toast.LENGTH_LONG).show()
                    }
            }
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.model_config_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.action_save, null)
            .setNegativeButton(R.string.action_cancel, null)
            .create()

        // The positive button is wired after show() so an invalid form keeps the dialog open.
        dialog.setOnShowListener {
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val provider = picked
                if (!provider.available) {
                    toast(R.string.msg_provider_unavailable)
                    return@setOnClickListener
                }
                val name = dialogBinding.name.text?.toString()?.trim().orEmpty().ifBlank { provider.label }
                val baseUrl = dialogBinding.baseUrl.text?.toString()?.trim().orEmpty()
                val modelName = dialogBinding.model.text?.toString()?.trim().orEmpty()
                if (baseUrl.isBlank()) {
                    toast(R.string.msg_fill_base_url)
                    return@setOnClickListener
                }
                if (modelName.isBlank()) {
                    toast(R.string.msg_fill_model)
                    return@setOnClickListener
                }
                val entity = (existing ?: ModelConfigEntity(
                    name = name,
                    provider = provider.id,
                    baseUrl = baseUrl,
                    modelName = modelName
                )).copy(name = name, provider = provider.id, baseUrl = baseUrl, modelName = modelName)
                lifecycleScope.launch {
                    val id = if (existing == null) {
                        db.modelConfigDao().insert(entity)
                    } else {
                        db.modelConfigDao().update(entity)
                        entity.id
                    }
                    secure.putApiKey(id, dialogBinding.apiKey.text?.toString().orEmpty())
                }
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun toast(resId: Int) = Toast.makeText(this, resId, Toast.LENGTH_SHORT).show()

    private inner class Adapter : RecyclerView.Adapter<ModelConfigHolder>() {

        private val items = mutableListOf<ModelConfigEntity>()

        fun submit(list: List<ModelConfigEntity>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ModelConfigHolder =
            ModelConfigHolder(ItemModelConfigBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: ModelConfigHolder, position: Int) {
            val item = items[position]
            holder.binding.name.text = item.name
            holder.binding.detail.text = "${ModelProvider.of(item.provider).label} · ${item.modelName}"
            holder.binding.btnActive.text = getString(if (item.active) R.string.action_enabled else R.string.action_enable)
            holder.binding.btnActive.setOnClickListener {
                lifecycleScope.launch {
                    db.modelConfigDao().clearActive()
                    db.modelConfigDao().setActive(item.id)
                }
            }
            holder.binding.btnDelete.setOnClickListener {
                lifecycleScope.launch {
                    secure.removeApiKey(item.id)
                    db.modelConfigDao().deleteById(item.id)
                }
            }
            holder.binding.root.setOnClickListener { showDialog(item) }
        }
    }
}

private class ModelConfigHolder(val binding: ItemModelConfigBinding) : RecyclerView.ViewHolder(binding.root)
