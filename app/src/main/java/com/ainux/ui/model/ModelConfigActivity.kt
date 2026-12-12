package com.ainux.ui.model

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.alibaba.android.arouter.facade.annotation.Route
import com.ainux.R
import com.ainux.ai.LlmClient
import com.ainux.ai.ModelProvider
import com.ainux.core.Routes
import com.ainux.data.AinuxDatabase
import com.ainux.data.SecurePrefs
import com.ainux.data.SettingsRepository
import com.ainux.data.entity.ModelConfigEntity
import com.ainux.databinding.ActivityModelConfigBinding
import com.ainux.databinding.DialogModelConfigBinding
import com.ainux.databinding.ItemModelConfigBinding
import com.ainux.ui.theme.ThemeController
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
        binding = ActivityModelConfigBinding.inflate(layoutInflater)
        setContentView(binding.root)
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
        val providers = ModelProvider.entries
        dialogBinding.provider.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, providers.map { it.label })
        val modelAdapter = ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, mutableListOf())
        dialogBinding.model.adapter = modelAdapter

        existing?.let {
            dialogBinding.name.setText(it.name)
            dialogBinding.baseUrl.setText(it.baseUrl)
            dialogBinding.apiKey.setText(secure.apiKey(it.id))
            dialogBinding.provider.setSelection(providers.indexOfFirst { p -> p.id == it.provider }.coerceAtLeast(0))
            modelAdapter.add(it.modelName)
        }

        dialogBinding.provider.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                if (existing == null) dialogBinding.baseUrl.setText(providers[position].defaultBaseUrl)
            }

            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        }

        dialogBinding.btnFetchModels.setOnClickListener {
            val baseUrl = dialogBinding.baseUrl.text?.toString().orEmpty()
            val key = dialogBinding.apiKey.text?.toString().orEmpty()
            if (baseUrl.isBlank() || key.isBlank()) {
                Toast.makeText(this, R.string.hint_base_url, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            lifecycleScope.launch {
                llm.listModels(baseUrl, key)
                    .onSuccess { models ->
                        modelAdapter.clear()
                        modelAdapter.addAll(models)
                        if (models.isEmpty()) Toast.makeText(this@ModelConfigActivity, R.string.loading, Toast.LENGTH_SHORT).show()
                    }
                    .onFailure { Toast.makeText(this@ModelConfigActivity, it.message, Toast.LENGTH_LONG).show() }
            }
        }

        AlertDialog.Builder(this)
            .setTitle(R.string.model_config_title)
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.action_save) { _, _ ->
                val provider = providers[dialogBinding.provider.selectedItemPosition]
                val model = dialogBinding.model.selectedItem?.toString().orEmpty()
                val entity = (existing ?: ModelConfigEntity(name = "", provider = provider.id, baseUrl = "", modelName = "")).copy(
                    name = dialogBinding.name.text?.toString()?.ifBlank { provider.label } ?: provider.label,
                    provider = provider.id,
                    baseUrl = dialogBinding.baseUrl.text?.toString().orEmpty(),
                    modelName = model
                )
                lifecycleScope.launch {
                    val id = if (existing == null) db.modelConfigDao().insert(entity) else {
                        db.modelConfigDao().update(entity)
                        entity.id
                    }
                    secure.putApiKey(id, dialogBinding.apiKey.text?.toString().orEmpty())
                }
            }
            .setNegativeButton(R.string.action_cancel, null)
            .show()
    }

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
