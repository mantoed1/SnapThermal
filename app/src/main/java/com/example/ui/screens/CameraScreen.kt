package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop32
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.FaceRetouchingOff
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TimerOff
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.CaptureTimer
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
import kotlinx.coroutines.launch

@Composable
fun CameraScreen(
  cameraState: com.example.ui.viewmodel.CameraUiState,
  settings: PrinterSettings,
  connectionState: PrinterConnectionState,
  onCycleFlash: () -> Unit,
  onToggleCameraLens: () -> Unit,
  onToggleAspect: () -> Unit,
  onCycleTimer: () -> Unit,
  onAutoSaveOriginalChange: (Boolean) -> Unit,
  onToggleBeautyFilter: () -> Unit,
  onTogglePaperWidth: () -> Unit,
  onOpenSettings: () -> Unit,
  onCaptureStarted: () -> Unit,
  onImageCaptured: (ImageProxy) -> Unit,
  onGalleryImageSelected: (Uri) -> Unit,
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

  val photoPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { uri ->
    if (uri != null) {
      onGalleryImageSelected(uri)
    }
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
  var countdownSeconds by remember { mutableStateOf<Int?>(null) }
  val isCountingDown = countdownSeconds != null
  val haptic = LocalHapticFeedback.current

  BackHandler(enabled = isCountingDown) {
    countdownSeconds = null
  }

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

  fun triggerImmediateCapture() {
    val capture = imageCapture ?: return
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

  LaunchedEffect(isCountingDown) {
    if (!isCountingDown) return@LaunchedEffect
    var remaining = countdownSeconds ?: return@LaunchedEffect
    while (remaining > 0) {
      countdownSeconds = remaining
      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      delay(1000L)
      remaining -= 1
    }
    countdownSeconds = null
    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    triggerImmediateCapture()
  }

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
          onClick = {
            countdownSeconds = null
            onOpenSettings()
          },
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
        // Auto-Save Original Toggle, Quick Timer Chip & Aspect Chip Row
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          AutoSaveOriginalTogglePill(
            checked = cameraState.autoSaveOriginal,
            onCheckedChange = onAutoSaveOriginalChange,
          )

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            val timerActive = settings.captureTimer != CaptureTimer.OFF
            Surface(
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .clickable(enabled = !isCountingDown && !cameraState.isCapturing, onClick = onCycleTimer)
                .testTag("camera_timer_chip"),
              color = if (timerActive) MaterialTheme.colorScheme.primaryContainer else CharcoalSurface,
              shape = RoundedCornerShape(50),
              border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (timerActive) ThermalOrange.copy(alpha = 0.75f) else CharcoalBorder,
              ),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(
                  imageVector = if (timerActive) Icons.Rounded.Timer else Icons.Rounded.TimerOff,
                  contentDescription = stringResource(R.string.cd_timer_toggle),
                  tint = if (timerActive) ThermalOrange else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(14.dp),
                )
                Text(
                  text = settings.captureTimer.shortLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = if (timerActive) ThermalOrange else MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                )
              }
            }

            Surface(
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(50))
                .clickable(enabled = !isCountingDown && !cameraState.isCapturing, onClick = onToggleAspect)
                .testTag("aspect_toggle_button"),
              color = CharcoalSurface,
              shape = RoundedCornerShape(50),
              border = androidx.compose.foundation.BorderStroke(1.dp, CharcoalBorder),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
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
                  maxLines = 1,
                )
              }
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

            // Subtle luminous preview hint & active pill when Smooth/Bright Skin filter is ON
            androidx.compose.animation.AnimatedVisibility(
              visible = cameraState.beautyFilterEnabled,
              enter = fadeIn(tween(180)),
              exit = fadeOut(tween(180)),
            ) {
              Box(modifier = Modifier.fillMaxSize()) {
                Box(
                  modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.09f)),
                )
                Surface(
                  modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .testTag("beauty_filter_active_badge"),
                  color = CarbonBlack.copy(alpha = 0.72f),
                  shape = RoundedCornerShape(50),
                  border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    ThermalOrange.copy(alpha = 0.7f),
                  ),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                  ) {
                    Icon(
                      imageVector = Icons.Rounded.AutoAwesome,
                      contentDescription = null,
                      tint = ThermalOrange,
                      modifier = Modifier.size(13.dp),
                    )
                    Text(
                      text = stringResource(R.string.beauty_filter_active_badge),
                      style = MaterialTheme.typography.labelSmall,
                      color = Color.White,
                      maxLines = 1,
                    )
                  }
                }
              }
            }

            // Animated Per-Second Self-Timer Countdown Overlay
            var lastCountdownDigit by remember { mutableStateOf(3) }
            if (countdownSeconds != null) {
              lastCountdownDigit = countdownSeconds!!
            }
            androidx.compose.animation.AnimatedVisibility(
              visible = isCountingDown,
              enter = fadeIn(tween(140)),
              exit = fadeOut(tween(140)),
            ) {
              CountdownOverlay(
                seconds = countdownSeconds ?: lastCountdownDigit,
                onCancel = { countdownSeconds = null },
              )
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

        // Dynamic Storage Status Micro-Badge
        val badgeColor by animateColorAsState(
          targetValue = if (cameraState.autoSaveOriginal) {
            ThermalOrange
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
          label = "storage_badge_color",
        )
        Row(
          modifier = Modifier.padding(top = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Icon(
            imageVector = if (cameraState.autoSaveOriginal) {
              Icons.Rounded.PhotoLibrary
            } else {
              Icons.Rounded.Lock
            },
            contentDescription = null,
            tint = if (cameraState.autoSaveOriginal) ThermalOrange else badgeColor,
            modifier = Modifier.size(12.dp),
          )
          Text(
            text = stringResource(
              if (cameraState.autoSaveOriginal) {
                R.string.auto_save_active_badge
              } else {
                R.string.zero_storage_badge
              },
            ),
            style = MaterialTheme.typography.labelSmall,
            color = badgeColor,
          )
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

      // Bottom Bar: [Switch Camera, Beauty Filter], Shutter, [Gallery Picker, Quick Paper Toggle]
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        // Left group: Switch Camera + Smooth/Bright Skin Filter (immediately left of Shutter)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(
            onClick = onToggleCameraLens,
            enabled = hasCameraPermission && !cameraState.isCapturing && !isCountingDown,
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(CharcoalElevated)
              .border(1.dp, CharcoalBorder, CircleShape)
              .testTag("switch_camera_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Cameraswitch,
              contentDescription = stringResource(R.string.cd_switch_camera),
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(23.dp),
            )
          }

          BeautyFilterToggleButton(
            enabled = cameraState.beautyFilterEnabled,
            interactive = !cameraState.isCapturing && !isCountingDown,
            onToggle = onToggleBeautyFilter,
          )
        }

        // Tactile Double-Ring Shutter Button (morphs into Cancel button during countdown)
        val shutterScale by animateFloatAsState(
          targetValue = if (cameraState.isCapturing) 0.90f else if (isCountingDown) 0.95f else 1f,
          label = "shutter_scale",
        )
        val shutterInnerColor by animateColorAsState(
          targetValue = when {
            !hasCameraPermission -> CharcoalBorder
            isCountingDown -> MaterialTheme.colorScheme.error
            else -> ThermalOrange
          },
          label = "shutter_color",
        )
        Box(
          modifier = Modifier
            .size(74.dp)
            .scale(shutterScale)
            .clip(CircleShape)
            .border(4.dp, if (isCountingDown) ThermalOrange else Color.White, CircleShape)
            .padding(6.dp)
            .clip(CircleShape)
            .background(shutterInnerColor)
            .clickable(enabled = hasCameraPermission && !cameraState.isCapturing) {
              if (isCountingDown) {
                countdownSeconds = null
              } else if (settings.captureTimer.seconds > 0) {
                if (imageCapture != null) {
                  countdownSeconds = settings.captureTimer.seconds
                }
              } else {
                triggerImmediateCapture()
              }
            }
            .testTag("shutter_button"),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = if (isCountingDown) Icons.Rounded.Close else Icons.Rounded.PhotoCamera,
            contentDescription = stringResource(
              if (isCountingDown) R.string.cd_cancel_timer else R.string.cd_shutter,
            ),
            tint = Color.White,
            modifier = Modifier.size(28.dp),
          )
        }

        // Right group: Gallery Picker (right of Shutter) + Quick Paper Toggle (58mm / 80mm)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          IconButton(
            onClick = {
              photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
              )
            },
            enabled = !cameraState.isCapturing && !isCountingDown,
            modifier = Modifier
              .size(48.dp)
              .clip(CircleShape)
              .background(CharcoalElevated)
              .border(1.dp, CharcoalBorder, CircleShape)
              .testTag("gallery_picker_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.PhotoLibrary,
              contentDescription = stringResource(R.string.cd_pick_gallery),
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(22.dp),
            )
          }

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
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.ReceiptLong,
                  contentDescription = stringResource(R.string.cd_paper_toggle),
                  tint = ThermalOrange,
                  modifier = Modifier.size(15.dp),
                )
                Text(
                  text = "${settings.paperWidth.mm}mm",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                )
              }
              Spacer(modifier = Modifier.height(1.dp))
              Text(
                text = "${settings.paperWidth.dotWidth}px",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CountdownOverlay(
  seconds: Int,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val ringSweep = remember { Animatable(1f) }
  val pulseProgress = remember { Animatable(0f) }
  val isFinalSecond = seconds == 1

  LaunchedEffect(seconds) {
    ringSweep.snapTo(1f)
    pulseProgress.snapTo(0f)
    val sweepJob = launch {
      ringSweep.animateTo(
        targetValue = 0f,
        animationSpec = tween(durationMillis = 960, easing = LinearEasing),
      )
    }
    val pulseJob = launch {
      pulseProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
      )
    }
    sweepJob.join()
    pulseJob.join()
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(
        Brush.radialGradient(
          colors = listOf(
            CarbonBlack.copy(alpha = 0.60f),
            CarbonBlack.copy(alpha = 0.28f),
          ),
        ),
      )
      .clickable(onClick = onCancel)
      .testTag("countdown_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier.size(180.dp),
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val baseRadius = size.minDimension * 0.36f

        // Expanding pulse halo every second
        val pulseP = pulseProgress.value
        val haloRadius = baseRadius + (size.minDimension * 0.14f) * pulseP
        val haloAlpha = (1f - pulseP) * if (isFinalSecond) 0.72f else 0.45f
        drawCircle(
          color = ThermalOrange.copy(alpha = haloAlpha),
          radius = haloRadius,
          center = center,
          style = Stroke(width = (3.5.dp.toPx() * (1f - pulseP * 0.6f)).coerceAtLeast(1f)),
        )

        // Subtle inner backdrop disc
        drawCircle(
          color = CarbonBlack.copy(alpha = 0.48f),
          radius = baseRadius,
          center = center,
        )

        // Track ring
        drawCircle(
          color = Color.White.copy(alpha = 0.22f),
          radius = baseRadius,
          center = center,
          style = Stroke(width = 6.dp.toPx()),
        )

        // Smooth sweeping arc for the current second
        val arcSize = Size(baseRadius * 2f, baseRadius * 2f)
        val topLeft = Offset(center.x - baseRadius, center.y - baseRadius)
        drawArc(
          color = ThermalOrange,
          startAngle = -90f,
          sweepAngle = 360f * ringSweep.value,
          useCenter = false,
          topLeft = topLeft,
          size = arcSize,
          style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
        )
      }

      AnimatedContent(
        targetState = seconds,
        transitionSpec = {
          (
            scaleIn(
              initialScale = 1.55f,
              animationSpec = spring(
                dampingRatio = 0.52f,
                stiffness = Spring.StiffnessMedium,
              ),
            ) + fadeIn(animationSpec = tween(110))
            ) togetherWith (
            scaleOut(
              targetScale = 0.62f,
              animationSpec = tween(150),
            ) + fadeOut(animationSpec = tween(120))
            )
        },
        label = "countdown_number_anim",
      ) { displaySec ->
        Text(
          text = displaySec.toString(),
          style = MaterialTheme.typography.displayLarge.copy(
            fontSize = 72.sp,
            fontWeight = FontWeight.Bold,
          ),
          color = if (displaySec == 1) ThermalOrange else Color.White,
          textAlign = TextAlign.Center,
          modifier = Modifier.testTag("countdown_number_text"),
        )
      }
    }

    Surface(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = 16.dp),
      color = CarbonBlack.copy(alpha = 0.72f),
      shape = RoundedCornerShape(50),
      border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
    ) {
      Text(
        text = stringResource(R.string.timer_cancel_hint),
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.92f),
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
      )
    }
  }
}

@Composable
private fun BeautyFilterToggleButton(
  enabled: Boolean,
  interactive: Boolean,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val cd = stringResource(R.string.cd_beauty_filter)
  val stateDesc = stringResource(
    if (enabled) R.string.beauty_filter_state_on else R.string.beauty_filter_state_off,
  )
  val containerColor by animateColorAsState(
    targetValue = if (enabled) MaterialTheme.colorScheme.primaryContainer else CharcoalElevated,
    label = "beauty_filter_bg",
  )
  val borderColor by animateColorAsState(
    targetValue = if (enabled) ThermalOrange else CharcoalBorder,
    label = "beauty_filter_border",
  )
  val iconTint by animateColorAsState(
    targetValue = if (enabled) ThermalOrange else MaterialTheme.colorScheme.onSurface,
    label = "beauty_filter_icon",
  )
  val buttonScale by animateFloatAsState(
    targetValue = if (enabled) 1.04f else 1f,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "beauty_filter_scale",
  )

  Box(
    modifier = modifier
      .size(48.dp)
      .scale(buttonScale)
      .semantics(mergeDescendants = true) {
        contentDescription = cd
        stateDescription = stateDesc
      }
      .clip(CircleShape)
      .background(containerColor)
      .border(if (enabled) 1.5.dp else 1.dp, borderColor, CircleShape)
      .toggleable(
        value = enabled,
        enabled = interactive,
        role = Role.Switch,
        onValueChange = { onToggle() },
      )
      .testTag("beauty_filter_button"),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = if (enabled) {
        Icons.Rounded.FaceRetouchingNatural
      } else {
        Icons.Rounded.FaceRetouchingOff
      },
      contentDescription = null,
      tint = iconTint,
      modifier = Modifier.size(22.dp),
    )

    if (enabled) {
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .offset(x = (-7).dp, y = 7.dp)
          .size(7.dp)
          .clip(CircleShape)
          .background(ThermalOrange)
          .border(1.dp, Color.White, CircleShape),
      )
    }
  }
}

@Composable
private fun AutoSaveOriginalTogglePill(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val cd = stringResource(R.string.cd_auto_save_toggle)
  val stateDesc = stringResource(
    if (checked) R.string.auto_save_state_on else R.string.auto_save_state_off,
  )
  val trackColor by animateColorAsState(
    targetValue = if (checked) ThermalOrange else CharcoalBorder,
    label = "auto_save_track",
  )
  val borderColor by animateColorAsState(
    targetValue = if (checked) ThermalOrange.copy(alpha = 0.7f) else CharcoalBorder,
    label = "auto_save_border",
  )
  val thumbOffset by animateDpAsState(
    targetValue = if (checked) 17.dp else 3.dp,
    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
    label = "auto_save_thumb",
  )

  Box(
    modifier = modifier
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(50))
      .semantics(mergeDescendants = true) {
        contentDescription = cd
        stateDescription = stateDesc
      }
      .toggleable(
        value = checked,
        role = Role.Switch,
        onValueChange = onCheckedChange,
      )
      .testTag("auto_save_original_toggle"),
    contentAlignment = Alignment.CenterStart,
  ) {
    Surface(
      color = if (checked) MaterialTheme.colorScheme.primaryContainer else CharcoalSurface,
      shape = RoundedCornerShape(50),
      border = androidx.compose.foundation.BorderStroke(1.dp, borderColor),
    ) {
      Row(
        modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.PhotoLibrary,
          contentDescription = null,
          tint = if (checked) ThermalOrange else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(13.dp),
        )
        Text(
          text = stringResource(R.string.auto_save_toggle_label),
          style = MaterialTheme.typography.labelSmall,
          color = if (checked) {
            MaterialTheme.colorScheme.onSurface
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
        )
        // Compact sliding toggle track (34dp x 19dp)
        Box(
          modifier = Modifier
            .width(34.dp)
            .height(19.dp)
            .clip(CircleShape)
            .background(trackColor),
          contentAlignment = Alignment.CenterStart,
        ) {
          Box(
            modifier = Modifier
              .offset(x = thumbOffset)
              .size(14.dp)
              .clip(CircleShape)
              .background(if (checked) Color.White else MaterialTheme.colorScheme.onSurfaceVariant),
          )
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
