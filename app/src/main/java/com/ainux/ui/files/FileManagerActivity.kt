package com.ainux.ui.files

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.alibaba.android.arouter.facade.annotation.Route
import com.ainux.R
import com.ainux.core.Routes
import com.ainux.core.SystemBars
import com.ainux.data.AinuxDatabase
import com.ainux.data.SettingsRepository
import com.ainux.databinding.ActivityFileManagerBinding
import com.ainux.databinding.ItemFileBinding
import com.ainux.ui.theme.ThemeController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Route(path = Routes.FILE_MANAGER)
class FileManagerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityFileManagerBinding
    private val adapter = Adapter(::open)
    private var root: File = filesDir
    private var current: File = filesDir

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeController.applyColor(this, SettingsRepository.get(this).themeColor.value)
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding = ActivityFileManagerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBars.applyToAppBar(binding.toolbar)
        SystemBars.apply(binding.list, bottom = true)
        binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter

        val path = intent.getStringExtra(Routes.KEY_PATH)
        if (path != null) {
            root = File(path)
            current = root
        } else {
            lifecycleScope.launch {
                val running = withContext(Dispatchers.IO) {
                    AinuxDatabase.get(this@FileManagerActivity).linuxDao().listAll()
                        .firstOrNull { it.rootfsPath.isNotBlank() }
                }
                if (running != null) {
                    root = File(running.rootfsPath)
                    current = root
                }
                render()
            }
        }
        render()
    }

    private fun render() {
        binding.path.text = current.absolutePath
        val files = current.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name })).orEmpty()
        adapter.submit(files)
    }

    private fun open(file: File) {
        if (file.isDirectory) {
            current = file
            render()
        }
    }

    override fun onBackPressed() {
        if (current != root && current.parentFile != null && current.absolutePath.startsWith(root.absolutePath)) {
            current = current.parentFile ?: root
            render()
        } else {
            super.onBackPressed()
        }
    }

    private class Adapter(
        private val onClick: (File) -> Unit
    ) : RecyclerView.Adapter<Adapter.Holder>() {

        private val items = mutableListOf<File>()

        fun submit(list: List<File>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(ItemFileBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val file = items[position]
            holder.binding.name.text = file.name
            holder.binding.icon.setImageResource(if (file.isDirectory) R.drawable.ic_folder else R.drawable.ic_description)
            holder.binding.size.text = if (file.isDirectory) "" else "${file.length() / 1024} KB"
            holder.binding.root.setOnClickListener { onClick(file) }
        }

        class Holder(val binding: ItemFileBinding) : RecyclerView.ViewHolder(binding.root)
    }
}
