package com.ainux.ui.store

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.ainux.R
import com.ainux.databinding.ItemDistroBinding
import com.ainux.databinding.ItemVersionBinding
import com.ainux.linux.Distro
import com.ainux.linux.DistroCatalog
import com.ainux.linux.DistroVersion

class DistroAdapter(
    private val onInstall: (Distro, DistroVersion) -> Unit
) : RecyclerView.Adapter<DistroAdapter.Holder>() {

    private val items = mutableListOf<Distro>()

    fun submit(list: List<Distro>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemDistroBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val distro = items[position]
        holder.binding.name.text = distro.name
        holder.binding.summary.text = distro.summary
        if (!distro.available || distro.versions.isEmpty()) {
            holder.binding.versions.visibility = View.GONE
            holder.binding.summary.text = holder.binding.root.context.getString(R.string.store_unavailable)
            return
        }
        holder.binding.versions.visibility = View.VISIBLE
        holder.binding.versions.layoutManager = LinearLayoutManager(holder.binding.root.context)
        holder.binding.versions.adapter = VersionAdapter(distro, onInstall)
    }

    class Holder(val binding: ItemDistroBinding) : RecyclerView.ViewHolder(binding.root)
}

class VersionAdapter(
    private val distro: Distro,
    private val onInstall: (Distro, DistroVersion) -> Unit
) : RecyclerView.Adapter<VersionAdapter.Holder>() {

    private val items = distro.versions

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemVersionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val version = items[position]
        val context = holder.binding.root.context
        holder.binding.label.text = version.label
        holder.binding.arch.visibility = if (version.verified) View.GONE else View.VISIBLE
        holder.binding.arch.text = context.getString(
            R.string.store_version_unverified
        ) + " · " + DistroCatalog.arch()
        holder.binding.btnInstall.setOnClickListener { onInstall(distro, version) }
    }

    class Holder(val binding: ItemVersionBinding) : RecyclerView.ViewHolder(binding.root)
}
