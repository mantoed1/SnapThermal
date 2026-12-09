package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.PreviewScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SnapThermalTheme
import com.example.ui.viewmodel.SnapThermalViewModel

object SnapRoutes {
  const val CAMERA = "camera"
  const val PREVIEW = "preview"
  const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
    )
    setContent {
      SnapThermalTheme {
        val navController = rememberNavController()
        val viewModel: SnapThermalViewModel = viewModel()
        val lifecycleOwner = LocalLifecycleOwner.current

        DisposableEffect(lifecycleOwner, viewModel) {
          val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
              viewModel.onAppResumed()
            }
          }
          lifecycleOwner.lifecycle.addObserver(observer)
          onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        val settings by viewModel.settings.collectAsStateWithLifecycle()
        val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
        val devices by viewModel.devices.collectAsStateWithLifecycle()
        val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
        val cameraState by viewModel.cameraState.collectAsStateWithLifecycle()
        val previewState by viewModel.previewState.collectAsStateWithLifecycle()
        val printJobState by viewModel.printJobState.collectAsStateWithLifecycle()

        NavHost(
          navController = navController,
          startDestination = SnapRoutes.CAMERA,
        ) {
          composable(SnapRoutes.CAMERA) {
            CameraScreen(
              cameraState = cameraState,
              settings = settings,
              connectionState = connectionState,
              onCycleFlash = viewModel::cycleFlashMode,
              onToggleCameraLens = viewModel::toggleCameraLens,
              onToggleAspect = viewModel::toggleCaptureAspect,
              onCycleTimer = viewModel::cycleCaptureTimer,
              onAutoSaveOriginalChange = viewModel::setAutoSaveOriginal,
              onToggleBeautyFilter = viewModel::toggleBeautyFilter,
              onTogglePaperWidth = viewModel::togglePaperWidthQuick,
              onOpenSettings = {
                viewModel.resetPrintJobState()
                navController.navigate(SnapRoutes.SETTINGS)
              },
              onCaptureStarted = { viewModel.setCapturing(true) },
              onImageCaptured = { proxy ->
                viewModel.onImageCaptured(proxy) {
                  navController.navigate(SnapRoutes.PREVIEW) {
                    launchSingleTop = true
                  }
                }
              },
              onGalleryImageSelected = { uri ->
                viewModel.onGalleryImageSelected(uri) {
                  navController.navigate(SnapRoutes.PREVIEW) {
                    launchSingleTop = true
                  }
                }
              },
              onCaptureError = viewModel::onCaptureFailed,
            )
          }

          composable(SnapRoutes.PREVIEW) {
            PreviewScreen(
              previewState = previewState,
              settings = settings,
              connectionState = connectionState,
              devices = devices,
              printJobState = printJobState,
              onRetake = {
                viewModel.clearPreviewMemory()
                navController.popBackStack()
              },
              onBeautyFilterToggle = viewModel::setPreviewBeautyFilter,
              onBrightnessChange = viewModel::updateBrightness,
              onContrastChange = viewModel::updateContrast,
              onTimestampToggle = viewModel::toggleTimestamp,
              onWatermarkChange = viewModel::updateWatermarkNote,
              onDitheringModeChange = viewModel::setDitheringMode,
              onSaveToGallery = viewModel::savePreviewToGallery,
              onSaveToDocumentUri = viewModel::savePreviewToDocumentUri,
              onClearGalleryMessage = viewModel::clearGalleryMessage,
              onPrintNow = viewModel::printCurrentPhoto,
              onReprint = viewModel::printCurrentPhoto,
              onDoneAndClear = {
                viewModel.clearPreviewMemory()
                navController.popBackStack()
              },
              onDismissPrintError = viewModel::resetPrintJobState,
              onDismissQuickPrinterSheet = viewModel::dismissQuickPrinterSheet,
              onSelectPrinterAndPrint = { device ->
                viewModel.connectToDevice(device, printPhotoAfterConnect = true)
              },
              onOpenSettings = {
                viewModel.resetPrintJobState()
                navController.navigate(SnapRoutes.SETTINGS)
              },
            )
          }

          composable(SnapRoutes.SETTINGS) {
            SettingsScreen(
              settings = settings,
              connectionState = connectionState,
              devices = devices,
              isScanning = isScanning,
              printJobState = printJobState,
              onBack = {
                viewModel.resetPrintJobState()
                navController.popBackStack()
              },
              onSelectConnectionType = viewModel::selectConnectionType,
              onScanPrinters = viewModel::scanPrinters,
              onConnectDevice = { device ->
                viewModel.connectToDevice(device, printPhotoAfterConnect = false)
              },
              onDisconnectPrinter = viewModel::disconnectPrinter,
              onReconnectSavedPrinter = viewModel::reconnectSavedPrinter,
              onForgetSavedPrinter = viewModel::forgetSavedPrinter,
              onSelectPaperWidth = viewModel::setPaperWidth,
              onSelectDitheringMode = viewModel::setDitheringMode,
              onSelectPrintDensity = viewModel::setPrintDensity,
              onFeedLinesChange = viewModel::setFeedLines,
              onAutoCutChange = viewModel::setAutoCut,
              onSelectCaptureTimer = viewModel::setCaptureTimer,
              onTestPrint = viewModel::printTestPage,
            )
          }
        }
      }
    }
  }
}
