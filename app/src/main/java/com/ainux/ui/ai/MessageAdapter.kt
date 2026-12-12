package com.ainux.ui.ai

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.ainux.R
import com.ainux.data.entity.MessageEntity
import com.ainux.databinding.ItemMessageAiBinding
import com.ainux.databinding.ItemMessageTypingBinding
import com.ainux.databinding.ItemMessageUserBinding

/**
 * ChatGPT-web style message list: the user speaks in a right aligned bubble, Ainux answers as plain
 * full width text with an avatar and copy / read-aloud actions. A typing row is appended while the
 * model is working.
 */
class MessageAdapter(
    private val onLongClick: (MessageEntity) -> Unit,
    private val onCopy: (String) -> Unit,
    private val onSpeak: (String) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val items = mutableListOf<MessageEntity>()

    var typing: Boolean = false
        private set

    fun submit(list: List<MessageEntity>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun setTyping(value: Boolean) {
        if (typing == value) return
        typing = value
        if (value) notifyItemInserted(items.size) else notifyItemRemoved(items.size)
    }

    override fun getItemCount(): Int = items.size + if (typing) 1 else 0

    override fun getItemViewType(position: Int): Int = when {
        position >= items.size -> TYPE_TYPING
        items[position].role == ROLE_USER -> TYPE_USER
        else -> TYPE_AI
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_USER -> UserHolder(ItemMessageUserBinding.inflate(inflater, parent, false))
            TYPE_TYPING -> TypingHolder(ItemMessageTypingBinding.inflate(inflater, parent, false))
            else -> AiHolder(ItemMessageAiBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is TypingHolder) return
        val item = items[position]
        val context = holder.itemView.context
        when (holder) {
            is UserHolder -> {
                holder.binding.text.text = item.content
                holder.binding.meta.visibility = if (item.pinned) View.VISIBLE else View.GONE
                holder.binding.meta.text = context.getString(R.string.ai_meta_pinned)
                holder.binding.root.setOnLongClickListener { onLongClick(item); true }
            }
            is AiHolder -> {
                val isTool = item.role == ROLE_TOOL
                holder.binding.meta.text = when {
                    isTool -> context.getString(R.string.ai_meta_tool, item.toolName ?: "tool")
                    item.pinned -> context.getString(R.string.ai_meta_pinned)
                    else -> context.getString(R.string.ai_meta_assistant)
                }
                holder.binding.text.text = item.content
                holder.binding.btnCopy.setOnClickListener { onCopy(item.content) }
                holder.binding.btnSpeak.setOnClickListener { onSpeak(item.content) }
                holder.binding.root.setOnLongClickListener { onLongClick(item); true }
            }
        }
    }

    class UserHolder(val binding: ItemMessageUserBinding) : RecyclerView.ViewHolder(binding.root)
    class AiHolder(val binding: ItemMessageAiBinding) : RecyclerView.ViewHolder(binding.root)
    class TypingHolder(binding: ItemMessageTypingBinding) : RecyclerView.ViewHolder(binding.root)

    companion object {
        private const val TYPE_USER = 0
        private const val TYPE_AI = 1
        private const val TYPE_TYPING = 2
        private const val ROLE_USER = "user"
        private const val ROLE_TOOL = "tool"
    }
}
