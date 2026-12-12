package com.ainux.ui.terminal

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.ainux.databinding.ItemLineBinding

class LineAdapter : RecyclerView.Adapter<LineAdapter.Holder>() {

    private val lines = mutableListOf<String>()

    fun submit(newLines: List<String>) {
        lines.clear()
        lines.addAll(newLines)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = lines.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemLineBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.binding.line.text = lines[position]
    }

    class Holder(val binding: ItemLineBinding) : RecyclerView.ViewHolder(binding.root)
}
