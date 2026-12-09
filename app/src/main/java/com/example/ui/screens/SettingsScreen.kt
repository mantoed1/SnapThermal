package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.CaptureTimer
import com.example.data.model.ConnectionType
import com.example.data.model.DitheringMode
import com.example.data.model.PaperWidth
import com.example.data.model.PrintDensity
import com.example.data.model.PrintJobState
import com.example.data.model.PrinterConnectionState
import com.example.data.model.PrinterDevice
import com.example.data.model.PrinterSettings
import com.example.ui.components.PrinterDeviceRow
import com.example.ui.components.PrinterStatusPill
import com.example.ui.theme.CarbonBlack
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.ThermalOrange
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
  settings: PrinterSettings,
  connectionState: PrinterConnectionState,
  devices: List<PrinterDevice>,
  isScanning: Boolean,
  printJobState: PrintJobState,
  onBack: () -> Unit,
  onSelectConnectionType: (ConnectionType) -> Unit,
  onScanPrinters: () -> Unit,
  onConnectDevice: (PrinterDevice) -> Unit,
  onDisconnectPrinter: () -> Unit,
  onReconnectSavedPrinter: () -> Unit,
  onForgetSavedPrinter: () -> Unit,
  onSelectPaperWidth: (PaperWidth) -> Unit,
  onSelectDitheringMode: (DitheringMode) -> Unit,
  onSelectPrintDensity: (PrintDensity) -> Unit,
  onFeedLinesChange: (Int) -> Unit,
  onAutoCutChange: (Boolean) -> Unit,
  onSelectCaptureTimer: (CaptureTimer) -> Unit,
  onTestPrint: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current

  val requiredBtPermissions = remember {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      arrayOf(
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_CONNECT,
      )
    } else {
      arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
  }

  var hasBtPermissions by remember {
    mutableStateOf(
      requiredBtPermissions.all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
      },
    )
  }

  val btPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions(),
  ) { result ->
    hasBtPermissions = result.values.all { it }
    if (hasBtPermissions) {
      onScanPrinters()
      if (settings.selectedDeviceId != null) {
        onReconnectSavedPrinter()
      }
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
    ) {
      // Top Bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        IconButton(
          onClick = onBack,
          modifier = Modifier
            .size(48.dp)
            .testTag("settings_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.cd_back),
            tint = MaterialTheme.colorScheme.onBackground,
          )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.settings_title),
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.weight(1f),
        )
        PrinterStatusPill(
          connectionState = connectionState,
          onClick = {},
        )
      }

      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Section 1: Printer Connection
        SettingsSectionCard(title = stringResource(R.string.section_connection)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            ConnectionMethodChip(
              label = stringResource(R.string.conn_bluetooth),
              icon = Icons.Rounded.Bluetooth,
              selected = settings.connectionType == ConnectionType.BLUETOOTH,
              onClick = { onSelectConnectionType(ConnectionType.BLUETOOTH) },
              modifier = Modifier
                .weight(1f)
                .testTag("conn_bluetooth_chip"),
            )
            ConnectionMethodChip(
              label = stringResource(R.string.conn_usb),
              icon = Icons.Rounded.Usb,
              selected = settings.connectionType == ConnectionType.USB,
              onClick = { onSelectConnectionType(ConnectionType.USB) },
              modifier = Modifier
                .weight(1f)
                .testTag("conn_usb_chip"),
            )
          }

          if (settings.connectionType == ConnectionType.BLUETOOTH && !hasBtPermissions) {
            Surface(
              color = CharcoalElevated,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Text(
                  text = stringResource(R.string.bt_permission_needed),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                  onClick = { btPermissionLauncher.launch(requiredBtPermissions) },
                  colors = ButtonDefaults.buttonColors(containerColor = ThermalOrange),
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("grant_bluetooth_button"),
                ) {
                  Text(stringResource(R.string.grant_bt_permission))
                }
              }
            }
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedButton(
                onClick = onScanPrinters,
                enabled = !isScanning,
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .testTag("scan_printers_button"),
              ) {
                if (isScanning) {
                  CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = ThermalOrange,
                    modifier = Modifier.size(16.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(stringResource(R.string.scanning_printers))
                } else {
                  Icon(
                    imageVector = if (settings.connectionType == ConnectionType.BLUETOOTH) {
                      Icons.Rounded.BluetoothSearching
                    } else {
                      Icons.Rounded.Refresh
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(stringResource(R.string.scan_printers))
                }
              }

              if (connectionState is PrinterConnectionState.Connected) {
                TextButton(
                  onClick = onDisconnectPrinter,
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("disconnect_printer_button"),
                ) {
                  Text(
                    text = stringResource(R.string.disconnect_printer),
                    color = MaterialTheme.colorScheme.error,
                  )
                }
              }
            }

            // Saved printer banner (persisted in local DataStore for automatic reconnect)
            val savedId = settings.selectedDeviceId
            val savedName = settings.selectedDeviceName
            if (savedId != null && savedName != null) {
              val isSavedConnected =
                (connectionState as? PrinterConnectionState.Connected)?.device?.id
                  .equals(savedId, ignoreCase = true)
              val isSavedConnecting = connectionState is PrinterConnectionState.Connecting
              Surface(
                color = CharcoalElevated,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(
                  1.dp,
                  if (isSavedConnected) StatusConnected.copy(alpha = 0.6f) else ThermalOrange.copy(alpha = 0.45f),
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("saved_printer_banner"),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(
                    modifier = Modifier
                      .weight(1f)
                      .padding(end = 8.dp),
                  ) {
                    Text(
                      text = stringResource(R.string.saved_printer_label, savedName),
                      style = MaterialTheme.typography.labelLarge,
                      color = if (isSavedConnected) StatusConnected else MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = stringResource(R.string.saved_printer_auto_hint),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isSavedConnected && !isSavedConnecting) {
                      TextButton(
                        onClick = onReconnectSavedPrinter,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                          .minimumInteractiveComponentSize()
                          .testTag("reconnect_saved_printer_button"),
                      ) {
                        Text(
                          text = stringResource(R.string.reconnect_printer),
                          color = ThermalOrange,
                          style = MaterialTheme.typography.labelMedium,
                        )
                      }
                    }
                    TextButton(
                      onClick = onForgetSavedPrinter,
                      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                      modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("forget_saved_printer_button"),
                    ) {
                      Text(
                        text = stringResource(R.string.forget_printer),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium,
                      )
                    }
                  }
                }
              }
            }

            if (connectionState is PrinterConnectionState.Error) {
              Text(
                text = connectionState.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
              )
            }

            if (devices.isEmpty()) {
              Text(
                text = stringResource(R.string.no_printers_found),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                devices.forEach { dev ->
                  val isConnected =
                    (connectionState as? PrinterConnectionState.Connected)?.device?.id == dev.id
                  PrinterDeviceRow(
                    device = dev,
                    isConnected = isConnected,
                    isSelected = settings.selectedDeviceId == dev.id,
                    onClick = { onConnectDevice(dev) },
                  )
                }
              }
            }
          }
        }

        // Section 2: Camera Timer (Off / 3s / 5s / 10s)
        SettingsSectionCard(title = stringResource(R.string.section_camera)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Timer,
              contentDescription = null,
              tint = ThermalOrange,
              modifier = Modifier.size(18.dp),
            )
            Column {
              Text(
                text = stringResource(R.string.timer_setting_label),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = stringResource(R.string.timer_setting_desc),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf(
              CaptureTimer.OFF to R.string.timer_off,
              CaptureTimer.SEC_3 to R.string.timer_3s,
              CaptureTimer.SEC_5 to R.string.timer_5s,
              CaptureTimer.SEC_10 to R.string.timer_10s,
            ).forEach { (timerOption, labelRes) ->
              FilterChip(
                selected = settings.captureTimer == timerOption,
                onClick = { onSelectCaptureTimer(timerOption) },
                label = {
                  Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                  )
                },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = ThermalOrange,
                ),
                modifier = Modifier
                  .weight(1f)
                  .minimumInteractiveComponentSize()
                  .testTag("timer_option_${timerOption.seconds}"),
              )
            }
          }
        }

        // Section 3: Paper Width (58mm / 80mm)
        SettingsSectionCard(title = stringResource(R.string.section_paper)) {
          PaperOptionRow(
            title = stringResource(R.string.paper_58_title),
            subtitle = stringResource(R.string.paper_58_desc),
            selected = settings.paperWidth == PaperWidth.MM_58,
            onClick = { onSelectPaperWidth(PaperWidth.MM_58) },
            modifier = Modifier.testTag("paper_58_option"),
          )
          PaperOptionRow(
            title = stringResource(R.string.paper_80_title),
            subtitle = stringResource(R.string.paper_80_desc),
            selected = settings.paperWidth == PaperWidth.MM_80,
            onClick = { onSelectPaperWidth(PaperWidth.MM_80) },
            modifier = Modifier.testTag("paper_80_option"),
          )
        }

        // Section 3: Print Calibration
        SettingsSectionCard(title = stringResource(R.string.section_calibration)) {
          Text(
            text = stringResource(R.string.dithering_mode_label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = settings.ditheringMode == DitheringMode.FLOYD_STEINBERG,
              onClick = { onSelectDitheringMode(DitheringMode.FLOYD_STEINBERG) },
              label = { Text(stringResource(R.string.dither_floyd)) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = ThermalOrange,
              ),
              modifier = Modifier.weight(1f),
            )
            FilterChip(
              selected = settings.ditheringMode == DitheringMode.THRESHOLD,
              onClick = { onSelectDitheringMode(DitheringMode.THRESHOLD) },
              label = { Text(stringResource(R.string.dither_threshold)) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = ThermalOrange,
              ),
              modifier = Modifier.weight(1f),
            )
          }

          Text(
            text = stringResource(R.string.density_label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf(
              PrintDensity.LIGHT to R.string.density_light,
              PrintDensity.MEDIUM to R.string.density_medium,
              PrintDensity.DARK to R.string.density_dark,
            ).forEach { (density, labelRes) ->
              FilterChip(
                selected = settings.printDensity == density,
                onClick = { onSelectPrintDensity(density) },
                label = { Text(stringResource(labelRes)) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = ThermalOrange,
                ),
                modifier = Modifier
                  .weight(1f)
                  .testTag("density_${density.name.lowercase()}"),
              )
            }
          }

          Column {
            Text(
              text = stringResource(R.string.feed_lines_label, settings.feedLines),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
              value = settings.feedLines.toFloat(),
              onValueChange = { onFeedLinesChange(it.roundToInt()) },
              valueRange = 0f..5f,
              steps = 4,
              colors = SliderDefaults.colors(
                thumbColor = ThermalOrange,
                activeTrackColor = ThermalOrange,
              ),
              modifier = Modifier.testTag("feed_lines_slider"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.auto_cut_label),
                style = MaterialTheme.typography.bodyLarge,
                color = if (settings.paperWidth == PaperWidth.MM_80) {
                  MaterialTheme.colorScheme.onSurface
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
              )
              if (settings.paperWidth == PaperWidth.MM_58) {
                Text(
                  text = stringResource(R.string.auto_cut_disabled_hint),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Switch(
              checked = settings.autoCut && settings.paperWidth == PaperWidth.MM_80,
              onCheckedChange = onAutoCutChange,
              enabled = settings.paperWidth == PaperWidth.MM_80,
              colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ThermalOrange,
              ),
              modifier = Modifier.testTag("auto_cut_switch"),
            )
          }
        }

        // Test Print status message
        when (printJobState) {
          is PrintJobState.Success -> {
            Text(
              text = "Uji cetak terkirim ke ${printJobState.deviceName}",
              style = MaterialTheme.typography.bodyMedium,
              color = StatusConnected,
            )
          }
          is PrintJobState.Error -> {
            Text(
              text = printJobState.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.error,
            )
          }
          else -> Unit
        }
      }

      // Bottom Test Print Button
      Button(
        onClick = onTestPrint,
        enabled = printJobState !is PrintJobState.Printing,
        colors = ButtonDefaults.buttonColors(
          containerColor = ThermalOrange,
          contentColor = Color.White,
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
          .fillMaxWidth()
          .height(54.dp)
          .testTag("test_print_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Print,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.test_print),
          style = MaterialTheme.typography.labelLarge,
        )
      }
    }
  }
}

@Composable
private fun SettingsSectionCard(
  title: String,
  content: @Composable () -> Unit,
) {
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
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = ThermalOrange,
      )
      content()
    }
  }
}

@Composable
private fun ConnectionMethodChip(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick),
    color = if (selected) MaterialTheme.colorScheme.primaryContainer else CharcoalElevated,
    shape = RoundedCornerShape(12.dp),
    border = androidx.compose.foundation.BorderStroke(
      1.5.dp,
      if (selected) ThermalOrange else CharcoalBorder,
    ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) ThermalOrange else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) ThermalOrange else MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
private fun PaperOptionRow(
  title: String,
  subtitle: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(12.dp))
      .background(if (selected) MaterialTheme.colorScheme.primaryContainer else CharcoalElevated)
      .border(
        1.5.dp,
        if (selected) ThermalOrange else CharcoalBorder,
        RoundedCornerShape(12.dp),
      )
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    RadioButton(
      selected = selected,
      onClick = onClick,
      colors = RadioButtonDefaults.colors(selectedColor = ThermalOrange),
    )
    Spacer(modifier = Modifier.width(8.dp))
    Column {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
