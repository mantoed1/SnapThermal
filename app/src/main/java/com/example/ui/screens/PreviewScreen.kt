package com.example.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DitheringMode
import com.example.data.model.PaperWidth
import com.example.data.model.PrintJobState
import com.example.data.model.PrinterConnectionState
import com.example.data.model.PrinterDevice
import com.example.data.model.PrinterSettings
import com.example.domain.imaging.GallerySaver
import com.example.ui.components.PrinterDeviceRow
import com.example.ui.components.PrinterStatusPill
import com.example.ui.components.ThermalPaperSerratedEdge
import com.example.ui.theme.CarbonBlack
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.ReceiptInkBlack
import com.example.ui.theme.ReceiptPaperEdge
import com.example.ui.theme.ReceiptPaperWhite
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.ThermalOrange
import com.example.ui.viewmodel.PreviewUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewScreen(
  previewState: PreviewUiState,
  settings: PrinterSettings,
  connectionState: PrinterConnectionState,
  devices: List<PrinterDevice>,
  printJobState: PrintJobState,
  onRetake: () -> Unit,
  onBeautyFilterToggle: (Boolean) -> Unit,
  onBrightnessChange: (Float) -> Unit,
  onContrastChange: (Float) -> Unit,
  onTimestampToggle: (Boolean) -> Unit,
  onWatermarkChange: (String) -> Unit,
  onDitheringModeChange: (DitheringMode) -> Unit,
  onSaveToGallery: () -> Unit,
  onSaveToDocumentUri: (Uri) -> Unit,
  onClearGalleryMessage: () -> Unit,
  onPrintNow: () -> Unit,
  onReprint: () -> Unit,
  onDoneAndClear: () -> Unit,
  onDismissPrintError: () -> Unit,
  onDismissQuickPrinterSheet: () -> Unit,
  onSelectPrinterAndPrint: (PrinterDevice) -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onRetake)

  val snackbarHostState = remember { SnackbarHostState() }
  val createDocumentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("image/png"),
  ) { uri ->
    if (uri != null) {
      onSaveToDocumentUri(uri)
    }
  }

  LaunchedEffect(previewState.galleryMessage) {
    val msg = previewState.galleryMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      onClearGalleryMessage()
    }
  }

  val triggerSaveToGallery = {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      onSaveToGallery()
    } else {
      createDocumentLauncher.launch(GallerySaver.defaultFileName())
    }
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
    ) {
      // Top Bar: Close/Retake (X), Printer Status, Paper Spec Badge
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Surface(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onRetake)
            .testTag("retake_button"),
          color = CharcoalElevated,
          shape = RoundedCornerShape(50),
          border = androidx.compose.foundation.BorderStroke(1.dp, CharcoalBorder),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.cd_close_retake),
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = stringResource(R.string.retake),
              style = MaterialTheme.typography.labelLarge,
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

        Surface(
          color = MaterialTheme.colorScheme.primaryContainer,
          shape = RoundedCornerShape(50),
          border = androidx.compose.foundation.BorderStroke(1.dp, ThermalOrange.copy(alpha = 0.5f)),
        ) {
          Text(
            text = "${settings.paperWidth.mm}mm",
            style = MaterialTheme.typography.labelMedium,
            color = ThermalOrange,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }

      // Scrollable Receipt Card & Calibration Controls
      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Simulated Thermal Paper Receipt Card with Serrated Top & Bottom Edges
        val paperWidthFraction = if (settings.paperWidth == PaperWidth.MM_58) 0.78f else 0.94f
        Column(
          modifier = Modifier
            .fillMaxWidth(paperWidthFraction)
            .shadow(16.dp, RoundedCornerShape(4.dp)),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          ThermalPaperSerratedEdge(isTop = true)

          Column(
            modifier = Modifier
              .fillMaxWidth()
              .background(ReceiptPaperWhite)
              .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "SNAPTHERMAL // ${settings.paperWidth.mm}MM",
                style = MaterialTheme.typography.labelSmall,
                color = ReceiptInkBlack.copy(alpha = 0.65f),
              )
              Text(
                text = "${settings.paperWidth.dotWidth}px",
                style = MaterialTheme.typography.labelSmall,
                color = ReceiptInkBlack.copy(alpha = 0.65f),
              )
            }

            val bmp = previewState.previewBitmap
            if (bmp != null && !bmp.isRecycled) {
              Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = stringResource(R.string.cd_thermal_preview),
                contentScale = ContentScale.FillWidth,
                filterQuality = FilterQuality.None,
                modifier = Modifier
                  .fillMaxWidth()
                  .border(0.5.dp, ReceiptPaperEdge)
                  .testTag("thermal_preview_image"),
              )
            } else {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(220.dp),
                contentAlignment = Alignment.Center,
              ) {
                CircularProgressIndicator(color = ThermalOrange)
              }
            }
          }

          ThermalPaperSerratedEdge(isTop = false)
        }

        // Control Panel: Dithering Quick Toggle, Brightness, Contrast, Timestamp + Note
        Surface(
          modifier = Modifier.fillMaxWidth(),
          color = CharcoalSurface,
          shape = RoundedCornerShape(18.dp),
          border = androidx.compose.foundation.BorderStroke(1.dp, CharcoalBorder),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = ThermalOrange,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "Penyesuaian Cetak",
                style = MaterialTheme.typography.titleMedium,
              )
            }

            // Dithering mode chips
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              FilterChip(
                selected = settings.ditheringMode == DitheringMode.FLOYD_STEINBERG,
                onClick = { onDitheringModeChange(DitheringMode.FLOYD_STEINBERG) },
                label = {
                  Text(
                    text = stringResource(R.string.dither_floyd),
                    style = MaterialTheme.typography.labelSmall,
                  )
                },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = ThermalOrange,
                ),
                modifier = Modifier
                  .weight(1f)
                  .testTag("chip_floyd_steinberg"),
              )
              FilterChip(
                selected = settings.ditheringMode == DitheringMode.THRESHOLD,
                onClick = { onDitheringModeChange(DitheringMode.THRESHOLD) },
                label = {
                  Text(
                    text = stringResource(R.string.dither_threshold),
                    style = MaterialTheme.typography.labelSmall,
                  )
                },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = ThermalOrange,
                ),
                modifier = Modifier
                  .weight(1f)
                  .testTag("chip_threshold"),
              )
            }

            // Smooth & Bright Skin Filter toggle (synced with camera button for live before/after)
            Surface(
              color = if (previewState.beautyFilterEnabled) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
              } else {
                CharcoalElevated
              },
              shape = RoundedCornerShape(12.dp),
              border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (previewState.beautyFilterEnabled) {
                  ThermalOrange.copy(alpha = 0.65f)
                } else {
                  CharcoalBorder
                },
              ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.FaceRetouchingNatural,
                    contentDescription = null,
                    tint = if (previewState.beautyFilterEnabled) {
                      ThermalOrange
                    } else {
                      MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                  )
                  Column {
                    Text(
                      text = stringResource(R.string.beauty_filter_preview_label),
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = stringResource(R.string.beauty_filter_preview_desc),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
                Switch(
                  checked = previewState.beautyFilterEnabled,
                  onCheckedChange = onBeautyFilterToggle,
                  colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = ThermalOrange,
                  ),
                  modifier = Modifier.testTag("preview_beauty_filter_switch"),
                )
              }
            }

            // Brightness Slider
            Column {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = stringResource(R.string.brightness_label),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = "${previewState.brightness.roundToInt()}",
                  style = MaterialTheme.typography.labelMedium,
                )
              }
              Slider(
                value = previewState.brightness,
                onValueChange = onBrightnessChange,
                valueRange = -70f..70f,
                colors = SliderDefaults.colors(
                  thumbColor = ThermalOrange,
                  activeTrackColor = ThermalOrange,
                ),
                modifier = Modifier.testTag("brightness_slider"),
              )
            }

            // Contrast Slider
            Column {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = stringResource(R.string.contrast_label),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = String.format("%.2fx", previewState.contrast),
                  style = MaterialTheme.typography.labelMedium,
                )
              }
              Slider(
                value = previewState.contrast,
                onValueChange = onContrastChange,
                valueRange = 0.6f..1.8f,
                colors = SliderDefaults.colors(
                  thumbColor = ThermalOrange,
                  activeTrackColor = ThermalOrange,
                ),
                modifier = Modifier.testTag("contrast_slider"),
              )
            }

            // Timestamp toggle + 1-line watermark note
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = stringResource(R.string.timestamp_toggle),
                style = MaterialTheme.typography.bodyLarge,
              )
              Switch(
                checked = previewState.includeTimestamp,
                onCheckedChange = onTimestampToggle,
                colors = SwitchDefaults.colors(
                  checkedThumbColor = Color.White,
                  checkedTrackColor = ThermalOrange,
                ),
                modifier = Modifier.testTag("timestamp_switch"),
              )
            }

            OutlinedTextField(
              value = previewState.watermarkNote,
              onValueChange = onWatermarkChange,
              singleLine = true,
              placeholder = {
                Text(
                  text = stringResource(R.string.watermark_hint),
                  style = MaterialTheme.typography.bodyMedium,
                )
              },
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ThermalOrange,
                unfocusedBorderColor = CharcoalBorder,
              ),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("watermark_note_input"),
            )
          }
        }
      }

      // Bottom Action Row: Save to Gallery + Primary Print CTA
      val isPrinting = printJobState is PrintJobState.Printing
      val hasPreview = previewState.previewBitmap != null
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = triggerSaveToGallery,
          enabled = hasPreview && !previewState.isSavingToGallery && !isPrinting,
          shape = RoundedCornerShape(16.dp),
          border = androidx.compose.foundation.BorderStroke(
            1.5.dp,
            if (previewState.savedToGallery) StatusConnected else CharcoalBorder,
          ),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (previewState.savedToGallery) {
              StatusConnected.copy(alpha = 0.14f)
            } else {
              CharcoalElevated
            },
            contentColor = if (previewState.savedToGallery) {
              StatusConnected
            } else {
              MaterialTheme.colorScheme.onSurface
            },
          ),
          modifier = Modifier
            .weight(0.38f)
            .height(58.dp)
            .testTag("save_gallery_button"),
        ) {
          if (previewState.isSavingToGallery) {
            CircularProgressIndicator(
              color = ThermalOrange,
              strokeWidth = 2.dp,
              modifier = Modifier.size(18.dp),
            )
          } else {
            Icon(
              imageVector = if (previewState.savedToGallery) {
                Icons.Rounded.Check
              } else {
                Icons.Rounded.Download
              },
              contentDescription = stringResource(R.string.cd_save_gallery),
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(
                if (previewState.savedToGallery) R.string.saved_to_gallery else R.string.save_to_gallery,
              ),
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
            )
          }
        }

        Button(
          onClick = onPrintNow,
          enabled = !isPrinting && hasPreview,
          colors = ButtonDefaults.buttonColors(
            containerColor = ThermalOrange,
            contentColor = Color.White,
          ),
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier
            .weight(0.62f)
            .height(58.dp)
            .testTag("print_now_button"),
        ) {
          if (isPrinting) {
            CircularProgressIndicator(
              color = Color.White,
              strokeWidth = 2.5.dp,
              modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = stringResource(R.string.printing_progress),
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
            )
          } else {
            Icon(
              imageVector = Icons.Rounded.Print,
              contentDescription = null,
              modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = stringResource(R.string.print_now),
              style = MaterialTheme.typography.labelLarge,
              maxLines = 1,
            )
          }
        }
      }
    }

    SnackbarHost(
      hostState = snackbarHostState,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = 82.dp, start = 16.dp, end = 16.dp),
    )

    // Quick Printer Picker Sheet when user clicks Print while disconnected
    if (previewState.showQuickPrinterSheet) {
      ModalBottomSheet(
        onDismissRequest = onDismissQuickPrinterSheet,
        containerColor = CharcoalSurface,
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .navigationBarsPadding(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = stringResource(R.string.select_printer_title),
            style = MaterialTheme.typography.titleLarge,
          )
          Text(
            text = stringResource(R.string.select_printer_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          if (devices.isEmpty()) {
            Surface(
              color = CharcoalElevated,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = stringResource(R.string.no_printers_found),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
              )
            }
          } else {
            devices.take(5).forEach { device ->
              val isConn = (connectionState as? PrinterConnectionState.Connected)?.device?.id == device.id
              PrinterDeviceRow(
                device = device,
                isConnected = isConn,
                isSelected = settings.selectedDeviceId == device.id,
                onClick = { onSelectPrinterAndPrint(device) },
              )
            }
          }

          OutlinedButton(
            onClick = {
              onDismissQuickPrinterSheet()
              onOpenSettings()
            },
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize(),
          ) {
            Icon(
              imageVector = Icons.Rounded.Settings,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.open_full_settings))
          }
          Spacer(modifier = Modifier.height(12.dp))
        }
      }
    }

    // Print Completion Dialog (Reprint or Done -> clear RAM)
    if (printJobState is PrintJobState.Success) {
      AlertDialog(
        onDismissRequest = onDoneAndClear,
        containerColor = CharcoalSurface,
        icon = {
          Box(
            modifier = Modifier
              .size(56.dp)
              .clip(CircleShape)
              .background(StatusConnected.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.Rounded.CheckCircle,
              contentDescription = null,
              tint = StatusConnected,
              modifier = Modifier.size(32.dp),
            )
          }
        },
        title = {
          Text(
            text = stringResource(R.string.print_success_title),
            textAlign = TextAlign.Center,
          )
        },
        text = {
          Text(
            text = stringResource(R.string.print_success_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
        },
        confirmButton = {
          Button(
            onClick = onDoneAndClear,
            colors = ButtonDefaults.buttonColors(containerColor = ThermalOrange),
            modifier = Modifier.testTag("done_clear_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Done,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.done_clear))
          }
        },
        dismissButton = {
          TextButton(
            onClick = onReprint,
            modifier = Modifier.testTag("reprint_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Refresh,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = stringResource(R.string.reprint))
          }
        },
      )
    }

    // Print Error Dialog
    if (printJobState is PrintJobState.Error) {
      AlertDialog(
        onDismissRequest = onDismissPrintError,
        containerColor = CharcoalSurface,
        title = { Text("Cetak Gagal") },
        text = { Text(printJobState.message) },
        confirmButton = {
          Button(
            onClick = {
              onDismissPrintError()
              onPrintNow()
            },
            colors = ButtonDefaults.buttonColors(containerColor = ThermalOrange),
          ) {
            Text("Coba Lagi")
          }
        },
        dismissButton = {
          TextButton(onClick = onDismissPrintError) {
            Text("Tutup")
          }
        },
      )
    }
  }
}
