package com.ainux.ui.terminal

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.ainux.data.entity.LinuxInstanceEntity
import com.ainux.databinding.ItemLinuxBinding

class LinuxDrawerAdapter(
    private val onStart: (LinuxInstanceEntity) -> Unit,
    private val onSettings: (LinuxInstanceEntity) -> Unit,
    private val onUninstall: (LinuxInstanceEntity) -> Unit
) : RecyclerView.Adapter<LinuxDrawerAdapter.Holder>() {

    private val items = mutableListOf<LinuxInstanceEntity>()

    fun submit(list: List<LinuxInstanceEntity>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemLinuxBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.binding.name.text = item.name
        holder.binding.note.text = listOf(item.distroName, item.version, item.note)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
        holder.binding.root.setOnClickListener { onStart(item) }
        holder.binding.btnSettings.setOnClickListener { onSettings(item) }
        holder.binding.btnUninstall.setOnClickListener { onUninstall(item) }
    }

    class Holder(val binding: ItemLinuxBinding) : RecyclerView.ViewHolder(binding.root)
}
