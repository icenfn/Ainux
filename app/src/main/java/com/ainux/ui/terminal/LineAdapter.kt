package com.ainux.ui.terminal

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ainux.databinding.ItemLineBinding
import com.ainux.terminal.TerminalLine

/** Renders emulator lines with their colour spans into selectable monospace TextViews. */
class LineAdapter : ListAdapter<TerminalLine, LineAdapter.Holder>(Diff) {

    var fontSize: Int = 13

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemLineBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val line = getItem(position)
        holder.binding.line.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSize.toFloat())
        holder.binding.line.text = render(line)
    }

    private fun render(line: TerminalLine): CharSequence {
        val builder = SpannableStringBuilder(line.text)
        val length = builder.length
        line.spans.forEach { span ->
            val start = span.start.coerceIn(0, length)
            val end = span.end.coerceIn(start, length)
            if (start == end) return@forEach
            span.foreground?.let {
                builder.setSpan(ForegroundColorSpan(it), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            span.background?.let {
                builder.setSpan(BackgroundColorSpan(it), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (span.bold) {
                builder.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (span.underline) {
                builder.setSpan(UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return builder
    }

    class Holder(val binding: ItemLineBinding) : RecyclerView.ViewHolder(binding.root)

    private object Diff : DiffUtil.ItemCallback<TerminalLine>() {
        override fun areItemsTheSame(oldItem: TerminalLine, newItem: TerminalLine): Boolean =
            oldItem.text == newItem.text && oldItem.spans == newItem.spans

        override fun areContentsTheSame(oldItem: TerminalLine, newItem: TerminalLine): Boolean =
            oldItem == newItem
    }
}
