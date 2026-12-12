package com.ainux.ui.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.alibaba.android.arouter.facade.annotation.Route
import com.ainux.R
import com.ainux.core.Routes
import com.ainux.core.SystemBars
import com.ainux.core.diagnostics.ErrorEntry
import com.ainux.core.diagnostics.ErrorLogStore
import com.ainux.data.SettingsRepository
import com.ainux.databinding.ActivityErrorLogBinding
import com.ainux.databinding.ItemErrorLogBinding
import com.ainux.databinding.SheetErrorDetailBinding
import com.ainux.ui.theme.ThemeController
import com.google.android.material.bottomsheet.BottomSheetDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 错误日志页（参考 ESPhub 的 Diagnostics）：闪退与操作失败都落在这一页，点任意一条看完整堆栈，
 * 可复制、分享或删除；右上角可以触发一次测试崩溃来验证整条记录链路。
 */
@Route(path = Routes.ERROR_LOG)
class ErrorLogActivity : AppCompatActivity() {

    private lateinit var binding: ActivityErrorLogBinding
    private val adapter = ErrorLogAdapter(::openDetail)
    private val formatter = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeController.applyColor(this, SettingsRepository.get(this).themeColor.value)
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding = ActivityErrorLogBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBars.applyToAppBar(binding.toolbar)
        SystemBars.apply(binding.list, bottom = true)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.toolbar.inflateMenu(R.menu.menu_error_log)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_refresh -> reload()
                R.id.action_test_crash -> confirmTestCrash()
                R.id.action_clear -> confirmClear()
            }
            true
        }
        binding.list.layoutManager = LinearLayoutManager(this)
        binding.list.adapter = adapter
        reload()
    }

    private fun reload() {
        val entries = ErrorLogStore.list(this)
        adapter.submit(entries)
        binding.empty.visibility = if (entries.isEmpty()) View.VISIBLE else View.GONE
        binding.list.visibility = if (entries.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun openDetail(entry: ErrorEntry) {
        val detail = ErrorLogStore.read(this, entry.name)
        val sheetBinding = SheetErrorDetailBinding.inflate(layoutInflater)
        val dialog = BottomSheetDialog(this)
        dialog.setContentView(sheetBinding.root)
        sheetBinding.title.text = entry.scene.ifBlank { getString(R.string.label_error_detail) }
        sheetBinding.subtitle.text = formatter.format(Date(entry.millis))
        sheetBinding.detail.text = detail
        sheetBinding.btnCopy.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("ainux-error-log", detail))
            Toast.makeText(this, R.string.msg_copied, Toast.LENGTH_SHORT).show()
        }
        sheetBinding.btnShare.setOnClickListener {
            startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, entry.scene)
                        putExtra(Intent.EXTRA_TEXT, detail)
                    },
                    getString(R.string.action_share)
                )
            )
        }
        sheetBinding.btnDelete.setOnClickListener {
            ErrorLogStore.delete(this, entry.name)
            dialog.dismiss()
            reload()
        }
        dialog.show()
    }

    private fun confirmClear() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.action_clear_logs)
            .setMessage(R.string.msg_clear_confirm)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_ok) { _, _ ->
                ErrorLogStore.clear(this)
                reload()
            }
            .show()
    }

    private fun confirmTestCrash() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.label_test_crash)
            .setMessage(R.string.msg_test_crash)
            .setNegativeButton(R.string.action_cancel, null)
            .setPositiveButton(R.string.action_ok) { _, _ ->
                throw RuntimeException("Ainux 测试崩溃（来自错误日志页）")
            }
            .show()
    }

    private class ErrorLogAdapter(private val onClick: (ErrorEntry) -> Unit) :
        RecyclerView.Adapter<ErrorLogAdapter.Holder>() {

        private val items = mutableListOf<ErrorEntry>()

        fun submit(list: List<ErrorEntry>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(ItemErrorLogBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            val context = holder.binding.root.context
            holder.binding.scene.text = item.scene.ifBlank { context.getString(R.string.label_error_detail) }
            holder.binding.message.text = item.message
            holder.binding.time.text = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(item.millis))
            holder.binding.root.setOnClickListener { onClick(item) }
        }

        class Holder(val binding: ItemErrorLogBinding) : RecyclerView.ViewHolder(binding.root)
    }
}
