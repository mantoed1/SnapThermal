package com.example.data.printer

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.model.ConnectionType
import com.example.data.model.PrinterConnectionState
import com.example.data.model.PrinterDevice
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ThermalPrinterManager(private val context: Context) {

  companion object {
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private const val ACTION_USB_PERMISSION = "com.aistudio.snapthermal.USB_PERMISSION"
    private const val BT_CHUNK_SIZE = 1024
    private const val USB_TIMEOUT_MS = 5000
  }

  private val bluetoothManager: BluetoothManager? =
    context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
  private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
  private val usbManager: UsbManager? =
    context.getSystemService(Context.USB_SERVICE) as? UsbManager

  private val _connectionState =
    MutableStateFlow<PrinterConnectionState>(PrinterConnectionState.Disconnected)
  val connectionState: StateFlow<PrinterConnectionState> = _connectionState.asStateFlow()

  private val _devices = MutableStateFlow<List<PrinterDevice>>(emptyList())
  val devices: StateFlow<List<PrinterDevice>> = _devices.asStateFlow()

  private val _isScanning = MutableStateFlow(false)
  val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

  private val _bluetoothTurnedOn = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  val bluetoothTurnedOn: SharedFlow<Unit> = _bluetoothTurnedOn.asSharedFlow()

  @Volatile private var btSocket: BluetoothSocket? = null
  @Volatile private var connectedDevice: PrinterDevice? = null
  private var pendingUsbDevice: PrinterDevice? = null

  private val ioMutex = Mutex()
  private var receiversRegistered = false

  private val btDiscoveryReceiver = object : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(ctx: Context?, intent: Intent?) {
      when (intent?.action) {
        BluetoothDevice.ACTION_FOUND -> {
          val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
          } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
          }
          if (device != null && hasBluetoothConnectPermission()) {
            val address = device.address ?: return
            val name = device.name ?: "Bluetooth Printer"
            val item = PrinterDevice(
              id = address,
              name = name,
              connectionType = ConnectionType.BLUETOOTH,
              isPaired = device.bondState == BluetoothDevice.BOND_BONDED,
              subtitle = address,
            )
            if (_devices.value.none { it.id == item.id }) {
              _devices.value = _devices.value + item
            }
          }
        }
        BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
          _isScanning.value = false
        }
        BluetoothAdapter.ACTION_STATE_CHANGED -> {
          val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
          if (state == BluetoothAdapter.STATE_ON) {
            refreshDevices(ConnectionType.BLUETOOTH)
            _bluetoothTurnedOn.tryEmit(Unit)
          } else if (state == BluetoothAdapter.STATE_OFF || state == BluetoothAdapter.STATE_TURNING_OFF) {
            _isScanning.value = false
            if (connectedDevice?.connectionType == ConnectionType.BLUETOOTH) {
              closeSocketInternal()
              connectedDevice = null
              _connectionState.value = PrinterConnectionState.Disconnected
            }
          }
        }
        BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
          val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
          } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
          }
          val active = connectedDevice
          if (device != null &&
            active?.connectionType == ConnectionType.BLUETOOTH &&
            device.address.equals(active.id, ignoreCase = true)
          ) {
            closeSocketInternal()
            connectedDevice = null
            _connectionState.value = PrinterConnectionState.Disconnected
          }
        }
        UsbManager.ACTION_USB_DEVICE_ATTACHED,
        UsbManager.ACTION_USB_DEVICE_DETACHED -> {
          refreshUsbDevices()
          if (intent.action == UsbManager.ACTION_USB_DEVICE_DETACHED) {
            val active = connectedDevice
            if (active?.connectionType == ConnectionType.USB) {
              val stillAttached = usbManager?.deviceList?.values?.any { it.deviceName == active.id } == true
              if (!stillAttached) {
                connectedDevice = null
                _connectionState.value = PrinterConnectionState.Disconnected
              }
            }
          }
        }
        ACTION_USB_PERMISSION -> {
          val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
          val target = pendingUsbDevice
          pendingUsbDevice = null
          if (granted && target != null) {
            connectedDevice = target
            _connectionState.value = PrinterConnectionState.Connected(target)
          } else if (!granted) {
            _connectionState.value = PrinterConnectionState.Error("Izin akses USB OTG ditolak")
          }
        }
      }
    }
  }

  init {
    registerReceivers()
  }

  private fun registerReceivers() {
    if (receiversRegistered) return
    val filter = IntentFilter().apply {
      addAction(BluetoothDevice.ACTION_FOUND)
      addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
      addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
      addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
      addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
      addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
      addAction(ACTION_USB_PERMISSION)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      context.registerReceiver(btDiscoveryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
    } else {
      context.registerReceiver(btDiscoveryReceiver, filter)
    }
    receiversRegistered = true
  }

  fun hasBluetoothConnectPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun hasBluetoothScanPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    }
  }

  fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

  @SuppressLint("MissingPermission")
  fun isDeviceBonded(address: String): Boolean {
    if (!hasBluetoothConnectPermission() || !BluetoothAdapter.checkBluetoothAddress(address)) {
      return false
    }
    return bluetoothAdapter?.bondedDevices?.any {
      it.address.equals(address, ignoreCase = true)
    } == true
  }

  @SuppressLint("MissingPermission")
  fun buildSavedPrinterDevice(
    connectionType: ConnectionType,
    id: String,
    savedName: String,
  ): PrinterDevice {
    return when (connectionType) {
      ConnectionType.BLUETOOTH -> {
        val bonded = if (hasBluetoothConnectPermission() && BluetoothAdapter.checkBluetoothAddress(id)) {
          bluetoothAdapter?.bondedDevices?.firstOrNull { it.address.equals(id, ignoreCase = true) }
        } else {
          null
        }
        PrinterDevice(
          id = bonded?.address ?: id,
          name = bonded?.name?.takeIf { it.isNotBlank() } ?: savedName,
          connectionType = ConnectionType.BLUETOOTH,
          isPaired = bonded != null,
          subtitle = bonded?.address ?: id,
        )
      }
      ConnectionType.USB -> {
        val attached = usbManager?.deviceList?.values?.firstOrNull { it.deviceName == id }
        PrinterDevice(
          id = id,
          name = attached?.productName?.takeIf { it.isNotBlank() } ?: savedName,
          connectionType = ConnectionType.USB,
          isAttached = attached != null,
          subtitle = if (attached != null) {
            "VID:${String.format("%04X", attached.vendorId)} PID:${String.format("%04X", attached.productId)}"
          } else {
            ""
          },
        )
      }
    }
  }

  @SuppressLint("MissingPermission")
  fun refreshDevices(connectionType: ConnectionType) {
    when (connectionType) {
      ConnectionType.BLUETOOTH -> {
        if (!hasBluetoothConnectPermission()) {
          _devices.value = emptyList()
          return
        }
        val paired = bluetoothAdapter?.bondedDevices.orEmpty().map { dev ->
          PrinterDevice(
            id = dev.address,
            name = dev.name ?: "Printer Bluetooth",
            connectionType = ConnectionType.BLUETOOTH,
            isPaired = true,
            subtitle = dev.address,
          )
        }
        _devices.value = paired
      }
      ConnectionType.USB -> {
        refreshUsbDevices()
      }
    }
  }

  @SuppressLint("MissingPermission")
  fun startScan(connectionType: ConnectionType) {
    refreshDevices(connectionType)
    if (connectionType == ConnectionType.USB) {
      _isScanning.value = false
      return
    }
    if (!hasBluetoothScanPermission() || bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
      _isScanning.value = false
      return
    }
    if (bluetoothAdapter.isDiscovering) {
      bluetoothAdapter.cancelDiscovery()
    }
    _isScanning.value = bluetoothAdapter.startDiscovery()
  }

  private fun refreshUsbDevices() {
    val usbList = usbManager?.deviceList?.values.orEmpty()
      .filter { isLikelyThermalPrinter(it) }
      .map { dev ->
        val label = dev.productName?.takeIf { it.isNotBlank() }
          ?: "USB Thermal (${String.format("%04X:%04X", dev.vendorId, dev.productId)})"
        PrinterDevice(
          id = dev.deviceName,
          name = label,
          connectionType = ConnectionType.USB,
          isAttached = true,
          subtitle = "VID:${String.format("%04X", dev.vendorId)} PID:${String.format("%04X", dev.productId)}",
        )
      }
    _devices.value = usbList
  }

  private fun isLikelyThermalPrinter(device: UsbDevice): Boolean {
    for (i in 0 until device.interfaceCount) {
      val intf = device.getInterface(i)
      if (intf.interfaceClass == UsbConstants.USB_CLASS_PRINTER) return true
      for (e in 0 until intf.endpointCount) {
        val ep = intf.getEndpoint(e)
        if (ep.direction == UsbConstants.USB_DIR_OUT &&
          ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK
        ) {
          return true
        }
      }
    }
    return false
  }

  @SuppressLint("MissingPermission")
  suspend fun connect(
    device: PrinterDevice,
    silentOnFailure: Boolean = false,
  ): Result<PrinterDevice> = ioMutex.withLock {
    withContext(Dispatchers.IO) {
      // Reuse existing healthy connection if already connected to this exact device
      val existing = connectedDevice
      if (existing != null &&
        existing.connectionType == device.connectionType &&
        existing.id.equals(device.id, ignoreCase = true)
      ) {
        val stillAlive = when (device.connectionType) {
          ConnectionType.BLUETOOTH -> btSocket?.isConnected == true
          ConnectionType.USB -> usbManager?.deviceList?.values?.any {
            it.deviceName == device.id && usbManager.hasPermission(it)
          } == true
        }
        if (stillAlive) {
          _connectionState.value = PrinterConnectionState.Connected(existing)
          return@withContext Result.success(existing)
        }
      }

      closeSocketInternal()
      connectedDevice = null
      _connectionState.value = PrinterConnectionState.Connecting(device.name)

      fun fail(message: String, cause: Throwable): Result<PrinterDevice> {
        _connectionState.value = if (silentOnFailure) {
          PrinterConnectionState.Disconnected
        } else {
          PrinterConnectionState.Error(message)
        }
        return Result.failure(cause)
      }

      when (device.connectionType) {
        ConnectionType.BLUETOOTH -> {
          if (!hasBluetoothConnectPermission()) {
            val err = "Izin Bluetooth belum diberikan"
            return@withContext fail(err, SecurityException(err))
          }
          val adapter = bluetoothAdapter
          if (adapter == null || !adapter.isEnabled) {
            val err = "Bluetooth perangkat sedang nonaktif"
            return@withContext fail(err, IllegalStateException(err))
          }
          if (!BluetoothAdapter.checkBluetoothAddress(device.id)) {
            val err = "Alamat Bluetooth printer tidak valid"
            return@withContext fail(err, IllegalArgumentException(err))
          }
          if (hasBluetoothScanPermission() && adapter.isDiscovering) {
            adapter.cancelDiscovery()
            _isScanning.value = false
          }

          return@withContext try {
            val socket = openBluetoothSocketInternal(adapter, device.id)
            btSocket = socket
            connectedDevice = device
            _connectionState.value = PrinterConnectionState.Connected(device)
            Result.success(device)
          } catch (e: Exception) {
            closeSocketInternal()
            val msg = "Gagal terhubung ke ${device.name}: ${e.localizedMessage ?: "cek daya printer"}"
            fail(msg, e)
          }
        }

        ConnectionType.USB -> {
          val manager = usbManager
          val usbDev = manager?.deviceList?.values?.firstOrNull { it.deviceName == device.id }
          if (manager == null || usbDev == null) {
            val err = "Perangkat USB tidak terdeteksi"
            return@withContext fail(err, IllegalStateException(err))
          }
          if (!manager.hasPermission(usbDev)) {
            if (silentOnFailure) {
              return@withContext fail("Menunggu izin USB OTG", SecurityException("Izin USB belum diberikan"))
            }
            pendingUsbDevice = device
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              PendingIntent.FLAG_MUTABLE
            } else {
              0
            }
            val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
            val pi = PendingIntent.getBroadcast(context, 0, intent, flags)
            manager.requestPermission(usbDev, pi)
            return@withContext Result.failure(IllegalStateException("Menunggu izin USB OTG"))
          }
          connectedDevice = device
          _connectionState.value = PrinterConnectionState.Connected(device)
          Result.success(device)
        }
      }
    }
  }

  @SuppressLint("MissingPermission")
  private fun openBluetoothSocketInternal(
    adapter: BluetoothAdapter,
    address: String,
  ): BluetoothSocket {
    val btDevice = adapter.getRemoteDevice(address)
    // Primary: standard authenticated SPP RFCOMM socket
    var primarySocket: BluetoothSocket? = null
    return try {
      primarySocket = btDevice.createRfcommSocketToServiceRecord(SPP_UUID)
      primarySocket.connect()
      primarySocket
    } catch (primaryError: IOException) {
      try {
        primarySocket?.close()
      } catch (_: IOException) {
      }
      // Fallback: insecure SPP RFCOMM (widely needed by portable ESC/POS printers on reconnect)
      var fallbackSocket: BluetoothSocket? = null
      try {
        fallbackSocket = btDevice.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
        fallbackSocket.connect()
        fallbackSocket
      } catch (fallbackError: IOException) {
        try {
          fallbackSocket?.close()
        } catch (_: IOException) {
        }
        primaryError.addSuppressed(fallbackError)
        throw primaryError
      }
    }
  }

  @SuppressLint("MissingPermission")
  suspend fun sendEscPosBytes(bytes: ByteArray): Result<String> = ioMutex.withLock {
    withContext(Dispatchers.IO) {
      val current = connectedDevice
        ?: return@withContext Result.failure(IllegalStateException("Printer belum terhubung"))

      when (current.connectionType) {
        ConnectionType.BLUETOOTH -> {
          val adapter = bluetoothAdapter
          if (btSocket == null || btSocket?.isConnected != true) {
            // Re-establish dropped Bluetooth socket silently once before sending
            if (adapter != null && adapter.isEnabled && hasBluetoothConnectPermission() &&
              BluetoothAdapter.checkBluetoothAddress(current.id)
            ) {
              try {
                closeSocketInternal()
                btSocket = openBluetoothSocketInternal(adapter, current.id)
                _connectionState.value = PrinterConnectionState.Connected(current)
              } catch (e: IOException) {
                closeSocketInternal()
                connectedDevice = null
                _connectionState.value = PrinterConnectionState.Disconnected
                return@withContext Result.failure(IOException("Koneksi Bluetooth terputus", e))
              }
            } else {
              connectedDevice = null
              _connectionState.value = PrinterConnectionState.Disconnected
              return@withContext Result.failure(IOException("Koneksi Bluetooth terputus"))
            }
          }

          var offset = 0
          return@withContext try {
            writeBluetoothChunks(btSocket!!, bytes) { written -> offset = written }
            Result.success(current.name)
          } catch (e: IOException) {
            // Safe single retry ONLY if 0 bytes had been transmitted (stale idle socket)
            if (offset == 0 && adapter != null && adapter.isEnabled &&
              hasBluetoothConnectPermission() && BluetoothAdapter.checkBluetoothAddress(current.id)
            ) {
              try {
                closeSocketInternal()
                val reopened = openBluetoothSocketInternal(adapter, current.id)
                btSocket = reopened
                _connectionState.value = PrinterConnectionState.Connected(current)
                writeBluetoothChunks(reopened, bytes) { written -> offset = written }
                return@withContext Result.success(current.name)
              } catch (retryErr: IOException) {
                closeSocketInternal()
                connectedDevice = null
                _connectionState.value = PrinterConnectionState.Disconnected
                return@withContext Result.failure(retryErr)
              }
            }
            closeSocketInternal()
            connectedDevice = null
            _connectionState.value = PrinterConnectionState.Disconnected
            Result.failure(e)
          }
        }

        ConnectionType.USB -> {
          val manager = usbManager
          val usbDev = manager?.deviceList?.values?.firstOrNull { it.deviceName == current.id }
            ?: return@withContext Result.failure(IOException("Kabel USB printer terlepas"))
          if (!manager.hasPermission(usbDev)) {
            return@withContext Result.failure(SecurityException("Izin USB belum diberikan"))
          }

          val target = findBulkOutEndpoint(usbDev)
            ?: return@withContext Result.failure(IOException("Endpoint cetak USB tidak ditemukan"))

          val connection = manager.openDevice(usbDev)
            ?: return@withContext Result.failure(IOException("Gagal membuka koneksi USB"))

          return@withContext try {
            connection.claimInterface(target.first, true)
            var offset = 0
            while (offset < bytes.size) {
              val len = minOf(4096, bytes.size - offset)
              val slice = bytes.copyOfRange(offset, offset + len)
              val transferred = connection.bulkTransfer(target.second, slice, slice.size, USB_TIMEOUT_MS)
              if (transferred < 0) {
                throw IOException("Gagal mengirim data USB (bulkTransfer=$transferred)")
              }
              offset += transferred
            }
            connection.releaseInterface(target.first)
            Result.success(current.name)
          } catch (e: Exception) {
            Result.failure(e)
          } finally {
            connection.close()
          }
        }
      }
    }
  }

  suspend fun disconnect() = ioMutex.withLock {
    withContext(Dispatchers.IO) {
      closeSocketInternal()
      connectedDevice = null
      _connectionState.value = PrinterConnectionState.Disconnected
    }
  }

  private fun findBulkOutEndpoint(device: UsbDevice): Pair<UsbInterface, UsbEndpoint>? {
    // Prefer explicit printer interface class first
    for (pass in 0..1) {
      for (i in 0 until device.interfaceCount) {
        val intf = device.getInterface(i)
        if (pass == 0 && intf.interfaceClass != UsbConstants.USB_CLASS_PRINTER) continue
        for (e in 0 until intf.endpointCount) {
          val ep = intf.getEndpoint(e)
          if (ep.direction == UsbConstants.USB_DIR_OUT &&
            ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK
          ) {
            return intf to ep
          }
        }
      }
    }
    return null
  }

  private suspend fun writeBluetoothChunks(
    socket: BluetoothSocket,
    bytes: ByteArray,
    onProgress: (Int) -> Unit,
  ) {
    val stream = socket.outputStream
    var offset = 0
    while (offset < bytes.size) {
      val len = minOf(BT_CHUNK_SIZE, bytes.size - offset)
      stream.write(bytes, offset, len)
      stream.flush()
      offset += len
      onProgress(offset)
      if (offset < bytes.size) {
        delay(12L)
      }
    }
  }

  private fun closeSocketInternal() {
    try {
      btSocket?.close()
    } catch (_: IOException) {
    } finally {
      btSocket = null
    }
  }

  @SuppressLint("MissingPermission")
  fun release() {
    if (hasBluetoothScanPermission() && bluetoothAdapter?.isDiscovering == true) {
      bluetoothAdapter.cancelDiscovery()
    }
    closeSocketInternal()
    if (receiversRegistered) {
      try {
        context.unregisterReceiver(btDiscoveryReceiver)
      } catch (_: IllegalArgumentException) {
      }
      receiversRegistered = false
    }
  }
}
