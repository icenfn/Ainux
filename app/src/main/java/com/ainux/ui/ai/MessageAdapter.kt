package com.ainux.ui.ai

import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.ainux.data.entity.MessageEntity
import com.ainux.databinding.ItemMessageBinding
import com.google.android.material.color.MaterialColors

class MessageAdapter(
    private val onLongClick: (MessageEntity) -> Unit
) : RecyclerView.Adapter<MessageAdapter.Holder>() {

    private val items = mutableListOf<MessageEntity>()

    fun submit(list: List<MessageEntity>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemMessageBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        val context = holder.binding.root.context
        val isUser = item.role == "user"
        val isTool = item.role == "tool"

        holder.binding.text.text = if (isTool) "🛠 ${item.toolName ?: "tool"}\n${item.content}" else item.content
        holder.binding.meta.text = when {
            isUser -> "我"
            isTool -> "工具"
            item.pinned -> "AI · 置顶"
            else -> "AI"
        }
        holder.binding.bubble.layoutParams = (holder.binding.bubble.layoutParams as android.widget.LinearLayout.LayoutParams).apply {
            gravity = if (isUser) Gravity.END else Gravity.START
        }
        holder.binding.bubble.setCardBackgroundColor(
            MaterialColors.getColor(
                holder.binding.bubble,
                if (isUser) com.google.android.material.R.attr.colorPrimaryContainer
                else com.google.android.material.R.attr.colorSurfaceVariant
            )
        )
        holder.binding.text.setTextColor(
            MaterialColors.getColor(
                holder.binding.text,
                if (isUser) com.google.android.material.R.attr.colorOnPrimaryContainer
                else com.google.android.material.R.attr.colorOnSurfaceVariant
            )
        )
        holder.binding.root.setOnLongClickListener { onLongClick(item); true }
    }

    class Holder(val binding: ItemMessageBinding) : RecyclerView.ViewHolder(binding.root)
}
