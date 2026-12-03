package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Crop32
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.FlashMode
import com.example.data.model.PrinterConnectionState
import com.example.data.model.PrinterSettings
import com.example.ui.components.PrinterStatusPill
import com.example.ui.theme.CarbonBlack
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.ThermalOrange
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

@Composable
fun CameraScreen(
  cameraState: com.example.ui.viewmodel.CameraUiState,
  settings: PrinterSettings,
  connectionState: PrinterConnectionState,
  onCycleFlash: () -> Unit,
  onToggleCameraLens: () -> Unit,
  onToggleAspect: () -> Unit,
  onTogglePaperWidth: () -> Unit,
  onOpenSettings: () -> Unit,
  onCaptureStarted: () -> Unit,
  onImageCaptured: (ImageProxy) -> Unit,
  onCaptureError: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED,
    )
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
  ) { granted ->
    hasCameraPermission = granted
  }

  LaunchedEffect(Unit) {
    if (!hasCameraPermission) {
      permissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
  var activeCamera by remember { mutableStateOf<Camera?>(null) }
  var focusPoint by remember { mutableStateOf<Offset?>(null) }
  var showFlashEffect by remember { mutableStateOf(false) }

  LaunchedEffect(focusPoint) {
    if (focusPoint != null) {
      delay(900L)
      focusPoint = null
    }
  }

  LaunchedEffect(showFlashEffect) {
    if (showFlashEffect) {
      delay(140L)
      showFlashEffect = false
    }
  }

  val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(CarbonBlack)
      .statusBarsPadding()
      .navigationBarsPadding(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 600.dp)
        .align(Alignment.Center)
        .padding(horizontal = 16.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      // Top Bar: Flash, Printer Status Pill, Settings Gear
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Surface(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClick = onCycleFlash)
            .testTag("flash_toggle_button"),
          color = CharcoalElevated.copy(alpha = 0.88f),
          shape = CircleShape,
          border = androidx.compose.foundation.BorderStroke(1.dp, CharcoalBorder),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = when (cameraState.flashMode) {
                FlashMode.OFF -> Icons.Rounded.FlashOff
                FlashMode.AUTO -> Icons.Rounded.FlashAuto
                FlashMode.ON -> Icons.Rounded.FlashOn
              },
              contentDescription = stringResource(R.string.cd_flash_mode),
              tint = if (cameraState.flashMode == FlashMode.ON) {
                ThermalOrange
              } else {
                MaterialTheme.colorScheme.onSurface
              },
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = when (cameraState.flashMode) {
                FlashMode.OFF -> stringResource(R.string.flash_off)
                FlashMode.AUTO -> stringResource(R.string.flash_auto)
                FlashMode.ON -> stringResource(R.string.flash_on)
              },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        PrinterStatusPill(
          connectionState = connectionState,
          onClick = onOpenSettings,
          modifier = Modifier
            .weight(1f, fill = false)
            .padding(horizontal = 8.dp),
        )

        IconButton(
          onClick = onOpenSettings,
          modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(CharcoalElevated.copy(alpha = 0.88f))
            .border(1.dp, CharcoalBorder, CircleShape)
            .testTag("settings_button"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Settings,
            contentDescription = stringResource(R.string.cd_settings),
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      // Center Viewfinder Frame
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        // Zero-Storage & Aspect Chip Row
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            color = CharcoalSurface,
            shape = RoundedCornerShape(50),
            border = androidx.compose.foundation.BorderStroke(1.dp, CharcoalBorder),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = ThermalOrange,
                modifier = Modifier.size(13.dp),
              )
              Text(
                text = stringResource(R.string.zero_storage_badge),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Surface(
            modifier = Modifier
              .clip(RoundedCornerShape(50))
              .clickable(onClick = onToggleAspect)
              .testTag("aspect_toggle_button"),
            color = CharcoalSurface,
            shape = RoundedCornerShape(50),
            border = androidx.compose.foundation.BorderStroke(1.dp, CharcoalBorder),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Crop32,
                contentDescription = "Rasio Frame",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = cameraState.aspect.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .aspectRatio(cameraState.aspect.ratio)
            .clip(RoundedCornerShape(22.dp))
            .background(CharcoalSurface)
            .border(1.5.dp, CharcoalBorder, RoundedCornerShape(22.dp)),
          contentAlignment = Alignment.Center,
        ) {
          if (hasCameraPermission) {
            CameraXViewfinder(
              isFrontCamera = cameraState.isFrontCamera,
              flashMode = cameraState.flashMode,
              onBound = { capture, cam ->
                imageCapture = capture
                activeCamera = cam
              },
              onTapFocus = { x, y, previewView ->
                focusPoint = Offset(x, y)
                val factory = previewView.meteringPointFactory
                val point = factory.createPoint(x, y)
                val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                  .setAutoCancelDuration(3, TimeUnit.SECONDS)
                  .build()
                activeCamera?.cameraControl?.startFocusAndMetering(action)
              },
              modifier = Modifier.fillMaxSize(),
            )

            // Tap-to-focus reticle overlay
            focusPoint?.let { pt ->
              Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                  color = ThermalOrange,
                  radius = 30.dp.toPx(),
                  center = pt,
                  style = Stroke(width = 2.dp.toPx()),
                )
              }
            }

            // Shutter flash feedback
            androidx.compose.animation.AnimatedVisibility(
              visible = showFlashEffect,
              enter = fadeIn(tween(40)),
              exit = fadeOut(tween(120)),
            ) {
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .background(Color.White.copy(alpha = 0.65f)),
              )
            }

            if (cameraState.isCapturing) {
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .background(CarbonBlack.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
              ) {
                CircularProgressIndicator(color = ThermalOrange)
              }
            }
          } else {
            // Permission rationale state
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(64.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.Rounded.PhotoCamera,
                  contentDescription = null,
                  tint = ThermalOrange,
                  modifier = Modifier.size(32.dp),
                )
              }
              Text(
                text = stringResource(R.string.camera_permission_title),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
              )
              Text(
                text = stringResource(R.string.camera_permission_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
              Button(
                onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                colors = ButtonDefaults.buttonColors(containerColor = ThermalOrange),
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .testTag("grant_camera_button"),
              ) {
                Text(
                  text = stringResource(R.string.grant_camera_permission),
                  style = MaterialTheme.typography.labelLarge,
                )
              }
            }
          }
        }
      }

      if (cameraState.captureError != null) {
        Text(
          text = cameraState.captureError,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
          modifier = Modifier.padding(bottom = 6.dp),
        )
      }

      // Bottom Bar: Switch Camera, Shutter, Quick Paper Toggle (58mm / 80mm)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        IconButton(
          onClick = onToggleCameraLens,
          enabled = hasCameraPermission && !cameraState.isCapturing,
          modifier = Modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(CharcoalElevated)
            .border(1.dp, CharcoalBorder, CircleShape)
            .testTag("switch_camera_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Cameraswitch,
            contentDescription = stringResource(R.string.cd_switch_camera),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(26.dp),
          )
        }

        // Tactile Double-Ring Shutter Button
        val shutterScale by animateFloatAsState(
          targetValue = if (cameraState.isCapturing) 0.90f else 1f,
          label = "shutter_scale",
        )
        Box(
          modifier = Modifier
            .size(82.dp)
            .scale(shutterScale)
            .clip(CircleShape)
            .border(4.dp, Color.White, CircleShape)
            .padding(6.dp)
            .clip(CircleShape)
            .background(if (hasCameraPermission) ThermalOrange else CharcoalBorder)
            .clickable(enabled = hasCameraPermission && !cameraState.isCapturing) {
              val capture = imageCapture ?: return@clickable
              showFlashEffect = true
              onCaptureStarted()
              capture.takePicture(
                mainExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                  override fun onCaptureSuccess(image: ImageProxy) {
                    onImageCaptured(image)
                  }

                  override fun onError(exception: ImageCaptureException) {
                    onCaptureError(
                      exception.localizedMessage ?: "Gagal mengambil gambar kamera",
                    )
                  }
                },
              )
            }
            .testTag("shutter_button"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.Rounded.PhotoCamera,
            contentDescription = stringResource(R.string.cd_shutter),
            tint = Color.White,
            modifier = Modifier.size(30.dp),
          )
        }

        // Quick Paper Toggle (58mm / 80mm)
        Surface(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onTogglePaperWidth)
            .testTag("quick_paper_toggle"),
          color = CharcoalElevated,
          shape = RoundedCornerShape(16.dp),
          border = androidx.compose.foundation.BorderStroke(1.dp, ThermalOrange.copy(alpha = 0.65f)),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.ReceiptLong,
                contentDescription = stringResource(R.string.cd_paper_toggle),
                tint = ThermalOrange,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = "${settings.paperWidth.mm}mm",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
              text = "${settings.paperWidth.dotWidth}px",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun CameraXViewfinder(
  isFrontCamera: Boolean,
  flashMode: FlashMode,
  onBound: (ImageCapture, Camera) -> Unit,
  onTapFocus: (Float, Float, PreviewView) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val previewView = remember {
    PreviewView(context).apply {
      scaleType = PreviewView.ScaleType.FILL_CENTER
      implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    }
  }

  val cameraXFlash = when (flashMode) {
    FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
    FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
    FlashMode.ON -> ImageCapture.FLASH_MODE_ON
  }

  var boundImageCapture by remember { mutableStateOf<ImageCapture?>(null) }

  LaunchedEffect(cameraXFlash) {
    boundImageCapture?.flashMode = cameraXFlash
  }

  DisposableEffect(lifecycleOwner, isFrontCamera) {
    val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
    val executor = ContextCompat.getMainExecutor(context)
    var disposed = false

    cameraProviderFuture.addListener({
      if (disposed) return@addListener
      val cameraProvider = cameraProviderFuture.get()
      val preview = Preview.Builder().build().also {
        it.surfaceProvider = previewView.surfaceProvider
      }
      val capture = ImageCapture.Builder()
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
        .setFlashMode(cameraXFlash)
        .build()

      val selector = if (isFrontCamera) {
        CameraSelector.DEFAULT_FRONT_CAMERA
      } else {
        CameraSelector.DEFAULT_BACK_CAMERA
      }

      try {
        cameraProvider.unbindAll()
        val cam = cameraProvider.bindToLifecycle(
          lifecycleOwner,
          selector,
          preview,
          capture,
        )
        boundImageCapture = capture
        onBound(capture, cam)
      } catch (_: Exception) {
      }
    }, executor)

    previewView.setOnTouchListener { view, event ->
      if (event.action == MotionEvent.ACTION_UP) {
        view.performClick()
        onTapFocus(event.x, event.y, previewView)
      }
      true
    }

    onDispose {
      disposed = true
      try {
        ProcessCameraProvider.getInstance(context).get().unbindAll()
      } catch (_: Exception) {
      }
    }
  }

  AndroidView(
    factory = { previewView },
    modifier = modifier,
  )
}
