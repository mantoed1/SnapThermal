package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.camera.core.ImageProxy
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.model.CaptureAspect
import com.example.data.model.CaptureTimer
import com.example.data.model.ConnectionType
import com.example.data.model.DitheringMode
import com.example.data.model.FlashMode
import com.example.data.model.PaperWidth
import com.example.data.model.PrintDensity
import com.example.data.model.PrintJobState
import com.example.data.model.PrinterConnectionState
import com.example.data.model.PrinterDevice
import com.example.data.model.PrinterSettings
import com.example.data.preferences.PrinterSettingsRepository
import com.example.data.printer.ThermalPrinterManager
import com.example.domain.imaging.GallerySaver
import com.example.domain.imaging.MonochromeRaster
import com.example.domain.imaging.ThermalImageProcessor
import com.example.domain.printer.EscPosEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CameraUiState(
  val flashMode: FlashMode = FlashMode.OFF,
  val isFrontCamera: Boolean = false,
  val aspect: CaptureAspect = CaptureAspect.RATIO_3_4,
  val autoSaveOriginal: Boolean = false,
  val beautyFilterEnabled: Boolean = false,
  val isCapturing: Boolean = false,
  val captureError: String? = null,
)

data class PreviewUiState(
  val previewBitmap: Bitmap? = null,
  val beautyFilterEnabled: Boolean = false,
  val brightness: Float = 0f,
  val contrast: Float = 1.0f,
  val includeTimestamp: Boolean = true,
  val watermarkNote: String = "",
  val isProcessing: Boolean = false,
  val isSavingToGallery: Boolean = false,
  val savedToGallery: Boolean = false,
  val galleryMessage: String? = null,
  val showQuickPrinterSheet: Boolean = false,
)

class SnapThermalViewModel(application: Application) : AndroidViewModel(application) {

  private val settingsRepository = PrinterSettingsRepository(application)
  val printerManager = ThermalPrinterManager(application)

  val settings: StateFlow<PrinterSettings> = settingsRepository.settingsFlow.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000),
    initialValue = PrinterSettings(),
  )

  val connectionState: StateFlow<PrinterConnectionState> = printerManager.connectionState
  val devices: StateFlow<List<PrinterDevice>> = printerManager.devices
  val isScanning: StateFlow<Boolean> = printerManager.isScanning

  private val _cameraState = MutableStateFlow(CameraUiState())
  val cameraState: StateFlow<CameraUiState> = _cameraState.asStateFlow()

  private val _previewState = MutableStateFlow(PreviewUiState())
  val previewState: StateFlow<PreviewUiState> = _previewState.asStateFlow()

  private val _printJobState = MutableStateFlow<PrintJobState>(PrintJobState.Idle)
  val printJobState: StateFlow<PrintJobState> = _printJobState.asStateFlow()

  // Strictly RAM-only ephemeral holders — never persisted to disk
  private var sourceWorkingBitmap: Bitmap? = null
  private var currentRaster: MonochromeRaster? = null
  private var capturedTimestampMillis: Long = 0L
  private var renderJob: Job? = null

  // Persistent printer auto-reconnect coordination
  private var latestPersistedSettings: PrinterSettings? = null
  private var hasAttemptedStartupReconnect: Boolean = false
  private var userManuallyDisconnected: Boolean = false
  private var reconnectJob: Job? = null

  init {
    viewModelScope.launch {
      settingsRepository.settingsFlow.collect { currentSettings ->
        val previous = latestPersistedSettings
        latestPersistedSettings = currentSettings
        printerManager.refreshDevices(currentSettings.connectionType)

        if (!hasAttemptedStartupReconnect) {
          hasAttemptedStartupReconnect = true
          if (currentSettings.selectedDeviceId != null && currentSettings.selectedDeviceName != null) {
            attemptAutoReconnect(currentSettings, allowRetryDelay = true)
          }
        }

        val renderConfigChanged = previous == null ||
          previous.paperWidth != currentSettings.paperWidth ||
          previous.ditheringMode != currentSettings.ditheringMode ||
          previous.printDensity != currentSettings.printDensity
        if (sourceWorkingBitmap != null && renderConfigChanged) {
          schedulePreviewRender()
        }
      }
    }

    // Persist printer atomically whenever a connection genuinely succeeds (including async USB grant)
    viewModelScope.launch {
      printerManager.connectionState.collect { state ->
        if (state is PrinterConnectionState.Connected) {
          val dev = state.device
          val current = latestPersistedSettings
          val needsSave = current == null ||
            current.connectionType != dev.connectionType ||
            !current.selectedDeviceId.equals(dev.id, ignoreCase = true) ||
            current.selectedDeviceName != dev.name
          if (needsSave) {
            settingsRepository.saveConnectedPrinter(
              type = dev.connectionType,
              id = dev.id,
              name = dev.name,
            )
          }
        }
      }
    }

    // Reconnect automatically if the user turns Bluetooth ON while the app is open
    viewModelScope.launch {
      printerManager.bluetoothTurnedOn.collect {
        if (!userManuallyDisconnected) {
          attemptAutoReconnect(latestPersistedSettings, allowRetryDelay = true)
        }
      }
    }
  }

  fun onAppResumed() {
    val persisted = latestPersistedSettings ?: return
    printerManager.refreshDevices(persisted.connectionType)
    if (hasAttemptedStartupReconnect &&
      !userManuallyDisconnected &&
      connectionState.value is PrinterConnectionState.Disconnected &&
      persisted.selectedDeviceId != null &&
      persisted.selectedDeviceName != null
    ) {
      attemptAutoReconnect(persisted, allowRetryDelay = false)
    }
  }

  private fun attemptAutoReconnect(
    persisted: PrinterSettings?,
    allowRetryDelay: Boolean,
  ) {
    if (persisted == null || userManuallyDisconnected) return
    val savedId = persisted.selectedDeviceId ?: return
    val savedName = persisted.selectedDeviceName ?: return
    if (reconnectJob?.isActive == true) return
    val currentConn = connectionState.value
    if (currentConn is PrinterConnectionState.Connected || currentConn is PrinterConnectionState.Connecting) {
      return
    }
    if (persisted.connectionType == ConnectionType.BLUETOOTH &&
      (!printerManager.hasBluetoothConnectPermission() || !printerManager.isBluetoothEnabled())
    ) {
      return
    }

    reconnectJob = viewModelScope.launch {
      printerManager.refreshDevices(persisted.connectionType)
      val device = printerManager.buildSavedPrinterDevice(
        connectionType = persisted.connectionType,
        id = savedId,
        savedName = savedName,
      )
      val firstAttempt = printerManager.connect(device, silentOnFailure = true)
      if (firstAttempt.isFailure &&
        allowRetryDelay &&
        persisted.connectionType == ConnectionType.BLUETOOTH &&
        !userManuallyDisconnected &&
        printerManager.isBluetoothEnabled() &&
        printerManager.isDeviceBonded(savedId)
      ) {
        // After an app end-task/force-stop, some thermal printers need ~1s to release the old SPP socket
        delay(1200L)
        if (!userManuallyDisconnected && connectionState.value is PrinterConnectionState.Disconnected) {
          printerManager.connect(device, silentOnFailure = true)
        }
      }
    }
  }

  private suspend fun ensureConnectedToSavedPrinter(currentSettings: PrinterSettings): Boolean {
    if (connectionState.value is PrinterConnectionState.Connected) return true
    if (userManuallyDisconnected) return false
    val savedId = currentSettings.selectedDeviceId ?: return false
    val savedName = currentSettings.selectedDeviceName ?: return false

    // Wait for any in-flight startup reconnect attempt instead of competing for the socket
    val activeJob = reconnectJob
    if (activeJob != null && activeJob.isActive) {
      activeJob.join()
      if (connectionState.value is PrinterConnectionState.Connected) return true
    }

    val device = printerManager.buildSavedPrinterDevice(
      connectionType = currentSettings.connectionType,
      id = savedId,
      savedName = savedName,
    )
    return printerManager.connect(device, silentOnFailure = true).isSuccess
  }

  fun cycleFlashMode() {
    _cameraState.update { state ->
      val next = when (state.flashMode) {
        FlashMode.OFF -> FlashMode.AUTO
        FlashMode.AUTO -> FlashMode.ON
        FlashMode.ON -> FlashMode.OFF
      }
      state.copy(flashMode = next)
    }
  }

  fun toggleCameraLens() {
    _cameraState.update { it.copy(isFrontCamera = !it.isFrontCamera) }
  }

  fun toggleCaptureAspect() {
    _cameraState.update { state ->
      val next = if (state.aspect == CaptureAspect.RATIO_3_4) {
        CaptureAspect.RATIO_1_1
      } else {
        CaptureAspect.RATIO_3_4
      }
      state.copy(aspect = next)
    }
  }

  fun setAutoSaveOriginal(enabled: Boolean) {
    _cameraState.update { it.copy(autoSaveOriginal = enabled) }
  }

  fun toggleBeautyFilter() {
    _cameraState.update { it.copy(beautyFilterEnabled = !it.beautyFilterEnabled) }
  }

  fun setCapturing(capturing: Boolean) {
    _cameraState.update { it.copy(isCapturing = capturing, captureError = null) }
  }

  fun onCaptureFailed(message: String) {
    _cameraState.update { it.copy(isCapturing = false, captureError = message) }
  }

  fun clearCaptureError() {
    _cameraState.update { it.copy(captureError = null) }
  }

  fun togglePaperWidthQuick() {
    viewModelScope.launch {
      val next = if (settings.value.paperWidth == PaperWidth.MM_58) {
        PaperWidth.MM_80
      } else {
        PaperWidth.MM_58
      }
      settingsRepository.updatePaperWidth(next)
    }
  }

  fun onImageCaptured(
    imageProxy: ImageProxy,
    onReadyForPreview: () -> Unit,
  ) {
    val isFront = _cameraState.value.isFrontCamera
    val aspect = _cameraState.value.aspect
    val shouldAutoSaveOriginal = _cameraState.value.autoSaveOriginal
    val useBeautyFilter = _cameraState.value.beautyFilterEnabled
    val currentSettings = settings.value

    viewModelScope.launch {
      _previewState.update {
        PreviewUiState(
          isProcessing = true,
          beautyFilterEnabled = useBeautyFilter,
          brightness = 0f,
          contrast = 1.0f,
          includeTimestamp = true,
          watermarkNote = "",
        )
      }
      _printJobState.value = PrintJobState.Idle

      val captureResult = withContext(Dispatchers.Default) {
        ThermalImageProcessor.extractAndDecodeCapture(
          imageProxy = imageProxy,
          isFrontCamera = isFront,
          aspect = aspect,
          captureOriginal = shouldAutoSaveOriginal,
          maxWidth = PaperWidth.MM_80.dotWidth,
        )
      }

      val previousSource = sourceWorkingBitmap
      sourceWorkingBitmap = captureResult.workingBitmap
      previousSource?.recycle()
      val sessionTimestamp = System.currentTimeMillis()
      capturedTimestampMillis = sessionTimestamp

      // Automatically save the full-color original photo when toggle is ON (default is OFF)
      if (shouldAutoSaveOriginal) {
        val origBytes = captureResult.originalJpegBytes
        val origFallback = captureResult.originalFallbackBitmap
        val rotationDeg = captureResult.rotationDegrees
        val app = getApplication<Application>()

        viewModelScope.launch {
          val saveResult = withContext(Dispatchers.IO) {
            try {
              when {
                origBytes != null -> GallerySaver.saveOriginalJpegToGallery(
                  context = app,
                  jpegBytes = origBytes,
                  rotationDegrees = rotationDeg,
                  isFrontCamera = isFront,
                  fileName = GallerySaver.defaultOriginalFileName(sessionTimestamp),
                )
                origFallback != null -> GallerySaver.saveOriginalBitmapToGallery(
                  context = app,
                  bitmap = origFallback,
                  rotationDegrees = rotationDeg,
                  isFrontCamera = isFront,
                  fileName = GallerySaver.defaultOriginalFileName(sessionTimestamp),
                )
                else -> Result.failure(
                  IllegalStateException(app.getString(R.string.auto_save_original_failed_msg)),
                )
              }
            } finally {
              if (origFallback != null && !origFallback.isRecycled) {
                origFallback.recycle()
              }
            }
          }

          if (capturedTimestampMillis == sessionTimestamp && sourceWorkingBitmap != null) {
            val message = saveResult.fold(
              onSuccess = { app.getString(R.string.auto_saved_original_msg) },
              onFailure = { err ->
                err.localizedMessage ?: app.getString(R.string.auto_save_original_failed_msg)
              },
            )
            _previewState.update { it.copy(galleryMessage = message) }
          }
        }
      }

      val processed = withContext(Dispatchers.Default) {
        ThermalImageProcessor.processForThermalPrint(
          sourceBitmap = captureResult.workingBitmap,
          paperWidth = currentSettings.paperWidth,
          ditheringMode = currentSettings.ditheringMode,
          printDensity = currentSettings.printDensity,
          brightness = 0f,
          contrast = 1.0f,
          includeTimestamp = true,
          watermarkNote = "",
          timestampMillis = sessionTimestamp,
          beautyFilterEnabled = useBeautyFilter,
        )
      }

      currentRaster = processed.raster
      _previewState.update {
        it.copy(
          previewBitmap = processed.previewBitmap,
          isProcessing = false,
        )
      }
      _cameraState.update { it.copy(isCapturing = false) }
      onReadyForPreview()
    }
  }

  fun onGalleryImageSelected(
    uri: Uri,
    onReadyForPreview: () -> Unit,
  ) {
    val useBeautyFilter = _cameraState.value.beautyFilterEnabled
    val currentSettings = settings.value
    val app = getApplication<Application>()

    viewModelScope.launch {
      _cameraState.update { it.copy(isCapturing = true, captureError = null) }
      _previewState.update {
        PreviewUiState(
          isProcessing = true,
          beautyFilterEnabled = useBeautyFilter,
          brightness = 0f,
          contrast = 1.0f,
          includeTimestamp = true,
          watermarkNote = "",
        )
      }
      _printJobState.value = PrintJobState.Idle

      val decodeResult = withContext(Dispatchers.IO) {
        runCatching {
          ThermalImageProcessor.decodeWorkingBitmapFromUri(
            context = app,
            uri = uri,
            maxWidth = PaperWidth.MM_80.dotWidth,
          )
        }
      }

      val workingBitmap = decodeResult.getOrElse { err ->
        _previewState.value = PreviewUiState()
        _cameraState.update {
          it.copy(
            isCapturing = false,
            captureError = err.localizedMessage ?: app.getString(R.string.gallery_pick_error),
          )
        }
        return@launch
      }

      val previousSource = sourceWorkingBitmap
      sourceWorkingBitmap = workingBitmap
      previousSource?.recycle()
      val sessionTimestamp = System.currentTimeMillis()
      capturedTimestampMillis = sessionTimestamp

      val processed = withContext(Dispatchers.Default) {
        ThermalImageProcessor.processForThermalPrint(
          sourceBitmap = workingBitmap,
          paperWidth = currentSettings.paperWidth,
          ditheringMode = currentSettings.ditheringMode,
          printDensity = currentSettings.printDensity,
          brightness = 0f,
          contrast = 1.0f,
          includeTimestamp = true,
          watermarkNote = "",
          timestampMillis = sessionTimestamp,
          beautyFilterEnabled = useBeautyFilter,
        )
      }

      currentRaster = processed.raster
      _previewState.update {
        it.copy(
          previewBitmap = processed.previewBitmap,
          isProcessing = false,
        )
      }
      _cameraState.update { it.copy(isCapturing = false) }
      onReadyForPreview()
    }
  }

  fun setPreviewBeautyFilter(enabled: Boolean) {
    _previewState.update { it.copy(beautyFilterEnabled = enabled) }
    _cameraState.update { it.copy(beautyFilterEnabled = enabled) }
    schedulePreviewRender()
  }

  fun updateBrightness(value: Float) {
    _previewState.update { it.copy(brightness = value) }
    schedulePreviewRender(debounceMs = 25L)
  }

  fun updateContrast(value: Float) {
    _previewState.update { it.copy(contrast = value) }
    schedulePreviewRender(debounceMs = 25L)
  }

  fun toggleTimestamp(enabled: Boolean) {
    _previewState.update { it.copy(includeTimestamp = enabled) }
    schedulePreviewRender()
  }

  fun updateWatermarkNote(note: String) {
    _previewState.update { it.copy(watermarkNote = note.take(32)) }
    schedulePreviewRender(debounceMs = 60L)
  }

  fun setDitheringMode(mode: DitheringMode) {
    viewModelScope.launch {
      settingsRepository.updateDitheringMode(mode)
    }
  }

  private fun schedulePreviewRender(debounceMs: Long = 0L) {
    val src = sourceWorkingBitmap ?: return
    renderJob?.cancel()
    renderJob = viewModelScope.launch {
      if (debounceMs > 0L) delay(debounceMs)
      val prevState = _previewState.value
      val currentSettings = settings.value

      val processed = withContext(Dispatchers.Default) {
        ThermalImageProcessor.processForThermalPrint(
          sourceBitmap = src,
          paperWidth = currentSettings.paperWidth,
          ditheringMode = currentSettings.ditheringMode,
          printDensity = currentSettings.printDensity,
          brightness = prevState.brightness,
          contrast = prevState.contrast,
          includeTimestamp = prevState.includeTimestamp,
          watermarkNote = prevState.watermarkNote,
          timestampMillis = capturedTimestampMillis,
          beautyFilterEnabled = prevState.beautyFilterEnabled,
        )
      }

      val oldPreview = _previewState.value.previewBitmap
      currentRaster = processed.raster
      _previewState.update {
        it.copy(
          previewBitmap = processed.previewBitmap,
          isProcessing = false,
          savedToGallery = false,
        )
      }

      if (oldPreview != null && oldPreview !== processed.previewBitmap) {
        delay(120L)
        if (!oldPreview.isRecycled) {
          oldPreview.recycle()
        }
      }
    }
  }

  fun clearPreviewMemory() {
    renderJob?.cancel()
    val oldPreview = _previewState.value.previewBitmap
    val oldSource = sourceWorkingBitmap
    sourceWorkingBitmap = null
    currentRaster = null
    _previewState.value = PreviewUiState()
    _printJobState.value = PrintJobState.Idle

    viewModelScope.launch {
      delay(150L)
      if (oldPreview != null && !oldPreview.isRecycled) {
        oldPreview.recycle()
      }
      if (oldSource != null && !oldSource.isRecycled) {
        oldSource.recycle()
      }
    }
  }

  fun dismissQuickPrinterSheet() {
    _previewState.update { it.copy(showQuickPrinterSheet = false) }
  }

  fun openQuickPrinterSheet() {
    printerManager.refreshDevices(settings.value.connectionType)
    _previewState.update { it.copy(showQuickPrinterSheet = true) }
  }

  fun savePreviewToGallery() {
    val bmp = _previewState.value.previewBitmap ?: return
    if (bmp.isRecycled || _previewState.value.isSavingToGallery) return

    viewModelScope.launch {
      _previewState.update { it.copy(isSavingToGallery = true, galleryMessage = null) }
      val result = withContext(Dispatchers.IO) {
        GallerySaver.saveToMediaStoreGallery(getApplication(), bmp)
      }
      result.fold(
        onSuccess = {
          _previewState.update {
            it.copy(
              isSavingToGallery = false,
              savedToGallery = true,
              galleryMessage = "Foto tersimpan ke Galeri (Pictures/SnapThermal)",
            )
          }
        },
        onFailure = { err ->
          _previewState.update {
            it.copy(
              isSavingToGallery = false,
              galleryMessage = err.localizedMessage ?: "Gagal menyimpan foto ke Galeri",
            )
          }
        },
      )
    }
  }

  fun savePreviewToDocumentUri(uri: Uri) {
    val bmp = _previewState.value.previewBitmap ?: return
    if (bmp.isRecycled || _previewState.value.isSavingToGallery) return

    viewModelScope.launch {
      _previewState.update { it.copy(isSavingToGallery = true, galleryMessage = null) }
      val result = withContext(Dispatchers.IO) {
        GallerySaver.saveToDocumentUri(getApplication(), uri, bmp)
      }
      result.fold(
        onSuccess = {
          _previewState.update {
            it.copy(
              isSavingToGallery = false,
              savedToGallery = true,
              galleryMessage = "Foto tersimpan ke Galeri",
            )
          }
        },
        onFailure = { err ->
          _previewState.update {
            it.copy(
              isSavingToGallery = false,
              galleryMessage = err.localizedMessage ?: "Gagal menyimpan foto ke Galeri",
            )
          }
        },
      )
    }
  }

  fun clearGalleryMessage() {
    _previewState.update { it.copy(galleryMessage = null) }
  }

  fun printCurrentPhoto() {
    val raster = currentRaster ?: return
    val currentSettings = latestPersistedSettings ?: settings.value

    viewModelScope.launch {
      if (connectionState.value !is PrinterConnectionState.Connected) {
        val hasSaved = currentSettings.selectedDeviceId != null &&
          currentSettings.selectedDeviceName != null &&
          !userManuallyDisconnected
        if (hasSaved) {
          _printJobState.value = PrintJobState.Printing
          val reconnected = ensureConnectedToSavedPrinter(currentSettings)
          if (!reconnected) {
            _printJobState.value = PrintJobState.Idle
            printerManager.refreshDevices(currentSettings.connectionType)
            _previewState.update { it.copy(showQuickPrinterSheet = true) }
            return@launch
          }
        } else {
          printerManager.refreshDevices(currentSettings.connectionType)
          _previewState.update { it.copy(showQuickPrinterSheet = true) }
          return@launch
        }
      }

      _printJobState.value = PrintJobState.Printing
      val escPosBytes = withContext(Dispatchers.Default) {
        EscPosEncoder.encodeRasterPrintJob(
          raster = raster,
          paperWidth = currentSettings.paperWidth,
          feedLines = currentSettings.feedLines,
          autoCut = currentSettings.autoCut,
        )
      }

      val result = printerManager.sendEscPosBytes(escPosBytes)
      result.fold(
        onSuccess = { deviceName ->
          _printJobState.value = PrintJobState.Success(deviceName)
        },
        onFailure = { err ->
          _printJobState.value = PrintJobState.Error(
            err.localizedMessage ?: "Gagal mengirim data cetak ke printer",
          )
        },
      )
    }
  }

  fun printTestPage() {
    val currentSettings = latestPersistedSettings ?: settings.value

    viewModelScope.launch {
      if (connectionState.value !is PrinterConnectionState.Connected) {
        val hasSaved = currentSettings.selectedDeviceId != null &&
          currentSettings.selectedDeviceName != null &&
          !userManuallyDisconnected
        if (hasSaved) {
          _printJobState.value = PrintJobState.Printing
          val reconnected = ensureConnectedToSavedPrinter(currentSettings)
          if (!reconnected) {
            _printJobState.value = PrintJobState.Error(
              "Gagal menyambung otomatis ke ${currentSettings.selectedDeviceName}. Pastikan printer menyala & Bluetooth aktif.",
            )
            return@launch
          }
        } else {
          _printJobState.value = PrintJobState.Error("Hubungkan printer terlebih dahulu untuk Uji Cetak")
          return@launch
        }
      }

      _printJobState.value = PrintJobState.Printing
      val escPosBytes = withContext(Dispatchers.Default) {
        val raster = ThermalImageProcessor.buildTestPrintRaster(currentSettings)
        EscPosEncoder.encodeRasterPrintJob(
          raster = raster,
          paperWidth = currentSettings.paperWidth,
          feedLines = currentSettings.feedLines,
          autoCut = currentSettings.autoCut,
        )
      }
      val result = printerManager.sendEscPosBytes(escPosBytes)
      result.fold(
        onSuccess = { deviceName ->
          _printJobState.value = PrintJobState.Success(deviceName)
        },
        onFailure = { err ->
          _printJobState.value = PrintJobState.Error(
            err.localizedMessage ?: "Uji cetak gagal",
          )
        },
      )
    }
  }

  fun resetPrintJobState() {
    _printJobState.value = PrintJobState.Idle
  }

  // Settings actions
  fun selectConnectionType(type: ConnectionType) {
    viewModelScope.launch {
      settingsRepository.updateConnectionType(type)
      printerManager.refreshDevices(type)
    }
  }

  fun scanPrinters() {
    printerManager.startScan(settings.value.connectionType)
  }

  fun connectToDevice(device: PrinterDevice, printPhotoAfterConnect: Boolean = false) {
    reconnectJob?.cancel()
    userManuallyDisconnected = false
    viewModelScope.launch {
      val result = printerManager.connect(device, silentOnFailure = false)
      if (result.isSuccess) {
        settingsRepository.saveConnectedPrinter(
          type = device.connectionType,
          id = device.id,
          name = device.name,
        )
        if (printPhotoAfterConnect) {
          _previewState.update { it.copy(showQuickPrinterSheet = false) }
          printCurrentPhoto()
        }
      }
    }
  }

  fun reconnectSavedPrinter() {
    val current = latestPersistedSettings ?: settings.value
    val savedId = current.selectedDeviceId ?: return
    val savedName = current.selectedDeviceName ?: return
    reconnectJob?.cancel()
    userManuallyDisconnected = false
    viewModelScope.launch {
      printerManager.refreshDevices(current.connectionType)
      val device = printerManager.buildSavedPrinterDevice(
        connectionType = current.connectionType,
        id = savedId,
        savedName = savedName,
      )
      printerManager.connect(device, silentOnFailure = false)
    }
  }

  fun disconnectPrinter() {
    reconnectJob?.cancel()
    userManuallyDisconnected = true
    viewModelScope.launch {
      printerManager.disconnect()
    }
  }

  fun forgetSavedPrinter() {
    reconnectJob?.cancel()
    userManuallyDisconnected = true
    viewModelScope.launch {
      printerManager.disconnect()
      settingsRepository.clearSavedPrinter()
    }
  }

  fun setPaperWidth(paperWidth: PaperWidth) {
    viewModelScope.launch { settingsRepository.updatePaperWidth(paperWidth) }
  }

  fun setPrintDensity(density: PrintDensity) {
    viewModelScope.launch { settingsRepository.updatePrintDensity(density) }
  }

  fun setFeedLines(lines: Int) {
    viewModelScope.launch { settingsRepository.updateFeedLines(lines) }
  }

  fun setAutoCut(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.updateAutoCut(enabled) }
  }

  fun setCaptureTimer(timer: CaptureTimer) {
    viewModelScope.launch { settingsRepository.updateCaptureTimer(timer) }
  }

  fun cycleCaptureTimer() {
    val current = (latestPersistedSettings ?: settings.value).captureTimer
    val next = when (current) {
      CaptureTimer.OFF -> CaptureTimer.SEC_3
      CaptureTimer.SEC_3 -> CaptureTimer.SEC_5
      CaptureTimer.SEC_5 -> CaptureTimer.SEC_10
      CaptureTimer.SEC_10 -> CaptureTimer.OFF
    }
    setCaptureTimer(next)
  }

  override fun onCleared() {
    reconnectJob?.cancel()
    renderJob?.cancel()
    sourceWorkingBitmap?.recycle()
    sourceWorkingBitmap = null
    _previewState.value.previewBitmap?.recycle()
    currentRaster = null
    printerManager.release()
    super.onCleared()
  }
}
