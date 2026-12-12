package com.ainux.ui.ai

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.ainux.R
import com.ainux.data.entity.ConversationEntity
import com.ainux.databinding.ItemConversationBinding

class ConversationAdapter(
    private val onClick: (ConversationEntity) -> Unit,
    private val onLongClick: (ConversationEntity) -> Unit
) : RecyclerView.Adapter<ConversationAdapter.Holder>() {

    private val items = mutableListOf<ConversationEntity>()
    private var selectedId: Long = -1L

    fun submit(list: List<ConversationEntity>, selected: Long) {
        items.clear()
        items.addAll(list)
        selectedId = selected
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemConversationBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.binding.title.text = item.title
        holder.binding.pinIcon.visibility = if (item.pinned) View.VISIBLE else View.GONE
        holder.binding.root.setBackgroundResource(
            if (item.id == selectedId) R.drawable.bg_conversation else R.drawable.bg_conversation_clear
        )
        holder.binding.root.setOnClickListener { onClick(item) }
        holder.binding.root.setOnLongClickListener { onLongClick(item); true }
    }

    class Holder(val binding: ItemConversationBinding) : RecyclerView.ViewHolder(binding.root)
}
