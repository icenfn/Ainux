package com.ainux.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

data class UsbDeviceInfo(
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val productName: String?,
    val driverName: String,
    val granted: Boolean
)

/**
 * USB host + serial support built on usb-serial-for-android. Ainux talks to USB devices plugged into
 * the phone's charging port; the port itself cannot be turned into an arbitrary USB gadget without
 * kernel/root support (see TODO.md).
 */
class UsbSerialManager(private val context: Context) {

    private val usbManager = context.getSystemService(UsbManager::class.java)
    private val scope = CoroutineScope(Dispatchers.IO)

    private val _devices = MutableStateFlow<List<UsbDeviceInfo>>(emptyList())
    val devices: StateFlow<List<UsbDeviceInfo>> = _devices.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log.asStateFlow()

    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()

    private var port: UsbSerialPort? = null
    private var readJob: Job? = null
    private var permissionCallback: ((Boolean) -> Unit)? = null

    private val permissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != ACTION_USB_PERMISSION) return
            val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
            refresh()
            permissionCallback?.invoke(granted)
            permissionCallback = null
        }
    }

    init {
        ContextCompat.registerReceiver(
            context,
            permissionReceiver,
            IntentFilter(ACTION_USB_PERMISSION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    fun refresh() {
        val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
        _devices.value = drivers.map { driver ->
            val device = driver.device
            UsbDeviceInfo(
                deviceName = device.deviceName,
                vendorId = device.vendorId,
                productId = device.productId,
                productName = device.productName,
                driverName = driver.javaClass.simpleName,
                granted = usbManager.hasPermission(device)
            )
        }
    }

    fun requestPermission(deviceName: String, onResult: (Boolean) -> Unit) {
        val device = usbManager.deviceList.values.firstOrNull { it.deviceName == deviceName } ?: run {
            onResult(false)
            return
        }
        if (usbManager.hasPermission(device)) {
            onResult(true)
            return
        }
        permissionCallback = onResult
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val intent = PendingIntent.getBroadcast(context, 0, Intent(ACTION_USB_PERMISSION), flags)
        usbManager.requestPermission(device, intent)
    }

    fun open(deviceName: String, baudRate: Int = 115200): Result<Unit> = runCatching {
        close()
        val driver = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
            .firstOrNull { it.device.deviceName == deviceName }
            ?: throw IllegalStateException("未找到串口驱动")
        val device: UsbDevice = driver.device
        if (!usbManager.hasPermission(device)) throw IllegalStateException("没有 USB 权限")
        val connection = usbManager.openDevice(device) ?: throw IOException("无法打开 USB 设备")
        val serialPort = driver.ports.first()
        serialPort.open(connection)
        serialPort.setParameters(baudRate, UsbSerialPort.DATABITS_8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
        port = serialPort
        _open.value = true
        append("已打开 $deviceName @ $baudRate")
        readJob = scope.launch { readLoop(serialPort) }
    }.onFailure { append("打开失败: ${it.message}") }

    private fun readLoop(serialPort: UsbSerialPort) {
        val buffer = ByteArray(1024)
        val line = StringBuilder()
        while (_open.value) {
            val read = runCatching { serialPort.read(buffer, 200) }.getOrDefault(-1)
            if (read <= 0) continue
            for (i in 0 until read) {
                val char = buffer[i].toInt().toChar()
                if (char == '\n') {
                    append(line.toString())
                    line.clear()
                } else {
                    line.append(char)
                }
            }
        }
    }

    fun write(text: String): Result<Unit> = runCatching {
        val serialPort = port ?: throw IllegalStateException("串口未打开")
        serialPort.write((text + "\n").toByteArray(), 2000)
    }.onFailure { append("写入失败: ${it.message}") }

    fun close() {
        _open.value = false
        readJob?.cancel()
        runCatching { port?.close() }
        port = null
    }

    private fun append(line: String) {
        val list = _log.value + line
        _log.value = if (list.size > 500) list.takeLast(500) else list
    }

    companion object {
        private const val ACTION_USB_PERMISSION = "com.ainux.USB_PERMISSION"
    }
}
