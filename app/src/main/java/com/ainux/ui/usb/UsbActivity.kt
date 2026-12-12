package com.ainux.ui.usb

import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.alibaba.android.arouter.facade.annotation.Route
import com.ainux.R
import com.ainux.core.Routes
import com.ainux.core.SystemBars
import com.ainux.data.SettingsRepository
import com.ainux.databinding.ActivityUsbBinding
import com.ainux.databinding.ItemLineBinding
import com.ainux.databinding.ItemUsbDeviceBinding
import com.ainux.ui.theme.ThemeController
import com.ainux.usb.UsbDeviceInfo
import com.ainux.usb.UsbSerialManager
import com.ainux.usb.UsbSerialService
import kotlinx.coroutines.launch

@Route(path = Routes.USB)
class UsbActivity : AppCompatActivity() {

    private lateinit var binding: ActivityUsbBinding
    private lateinit var usb: UsbSerialManager
    private val deviceAdapter = DeviceAdapter(::onDeviceClick)
    private val logAdapter = LogAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeController.applyColor(this, SettingsRepository.get(this).themeColor.value)
        super.onCreate(savedInstanceState)
        SystemBars.edgeToEdge(this)
        binding = ActivityUsbBinding.inflate(layoutInflater)
        setContentView(binding.root)
        SystemBars.applyToAppBar(binding.toolbar)
        SystemBars.apply(binding.root, bottom = true)
        usb = UsbSerialManager(this)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.devices.layoutManager = LinearLayoutManager(this)
        binding.devices.adapter = deviceAdapter
        binding.log.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        binding.log.adapter = logAdapter
        binding.btnRefresh.setOnClickListener { usb.refresh() }
        binding.btnSend.setOnClickListener {
            val text = binding.input.text?.toString().orEmpty()
            if (text.isNotEmpty()) {
                usb.write(text)
                binding.input.setText("")
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { usb.devices.collect { deviceAdapter.submit(it) } }
                launch {
                    usb.log.collect {
                        logAdapter.submit(it)
                        if (it.isNotEmpty()) binding.log.scrollToPosition(it.size - 1)
                    }
                }
                launch { usb.open.collect { open -> UsbSerialService.startOrStop(this@UsbActivity, open) } }
            }
        }
        usb.refresh()
    }

    private fun onDeviceClick(device: UsbDeviceInfo) {
        if (usb.open.value) {
            usb.close()
            return
        }
        usb.requestPermission(device.deviceName) { granted ->
            if (!granted) {
                Toast.makeText(this, R.string.usb_no_device, Toast.LENGTH_SHORT).show()
                return@requestPermission
            }
            usb.open(device.deviceName).onFailure { Toast.makeText(this, it.message, Toast.LENGTH_LONG).show() }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        usb.close()
        UsbSerialService.stop(this)
    }

    private class DeviceAdapter(
        private val onClick: (UsbDeviceInfo) -> Unit
    ) : RecyclerView.Adapter<DeviceAdapter.Holder>() {

        private val items = mutableListOf<UsbDeviceInfo>()

        fun submit(list: List<UsbDeviceInfo>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(ItemUsbDeviceBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            holder.binding.name.text = item.productName ?: item.deviceName
            holder.binding.detail.text = "${item.driverName} · %04x:%04x · ${if (item.granted) "已授权" else "未授权"}"
                .format(item.vendorId, item.productId)
            holder.binding.root.setOnClickListener { onClick(item) }
        }

        class Holder(val binding: ItemUsbDeviceBinding) : RecyclerView.ViewHolder(binding.root)
    }

    private class LogAdapter : RecyclerView.Adapter<LogAdapter.Holder>() {

        private val lines = mutableListOf<String>()

        fun submit(list: List<String>) {
            lines.clear()
            lines.addAll(list)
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
}
