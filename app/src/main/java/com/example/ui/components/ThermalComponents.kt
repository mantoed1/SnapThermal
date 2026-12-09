package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConnectionType
import com.example.data.model.PrinterConnectionState
import com.example.data.model.PrinterDevice
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.ReceiptPaperEdge
import com.example.ui.theme.ReceiptPaperWhite
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusDisconnected
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.ThermalOrange

@Composable
fun PrinterStatusPill(
  connectionState: PrinterConnectionState,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val (dotColor, label) = when (connectionState) {
    is PrinterConnectionState.Connected -> {
      StatusConnected to stringResource(R.string.printer_connected, connectionState.device.name)
    }
    is PrinterConnectionState.Connecting -> {
      StatusWarning to stringResource(R.string.printer_connecting, connectionState.deviceName)
    }
    is PrinterConnectionState.Disconnected -> {
      StatusDisconnected to stringResource(R.string.printer_disconnected)
    }
    is PrinterConnectionState.Error -> {
      StatusDisconnected to stringResource(R.string.printer_disconnected)
    }
  }

  Surface(
    modifier = modifier
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(50))
      .clickable(onClick = onClick)
      .testTag("printer_status_pill"),
    color = CharcoalElevated.copy(alpha = 0.88f),
    shape = RoundedCornerShape(50),
    border = androidx.compose.foundation.BorderStroke(1.dp, CharcoalBorder),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier = Modifier
          .size(9.dp)
          .clip(CircleShape)
          .background(dotColor),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/**
 * Draws a crisp serrated/zig-zag thermal paper edge (top or bottom).
 */
@Composable
fun ThermalPaperSerratedEdge(
  isTop: Boolean,
  modifier: Modifier = Modifier,
  toothWidth: Dp = 10.dp,
  toothHeight: Dp = 6.dp,
  paperColor: Color = ReceiptPaperWhite,
) {
  Canvas(
    modifier = modifier
      .fillMaxWidth()
      .height(toothHeight),
  ) {
    val w = size.width
    val h = size.height
    val step = toothWidth.toPx().coerceAtLeast(6f)
    val path = Path()

    if (isTop) {
      path.moveTo(0f, h)
      var x = 0f
      while (x < w) {
        val mid = (x + step / 2f).coerceAtMost(w)
        val next = (x + step).coerceAtMost(w)
        path.lineTo(mid, 0f)
        path.lineTo(next, h)
        x += step
      }
      path.lineTo(w, h)
      path.close()
    } else {
      path.moveTo(0f, 0f)
      var x = 0f
      while (x < w) {
        val mid = (x + step / 2f).coerceAtMost(w)
        val next = (x + step).coerceAtMost(w)
        path.lineTo(mid, h)
        path.lineTo(next, 0f)
        x += step
      }
      path.lineTo(w, 0f)
      path.close()
    }

    drawPath(path = path, color = paperColor)
    drawLine(
      color = ReceiptPaperEdge,
      start = androidx.compose.ui.geometry.Offset(0f, if (isTop) h else 0f),
      end = androidx.compose.ui.geometry.Offset(w, if (isTop) h else 0f),
      strokeWidth = 1.dp.toPx(),
    )
  }
}

@Composable
fun PrinterDeviceRow(
  device: PrinterDevice,
  isConnected: Boolean,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val borderColor = when {
    isConnected -> StatusConnected
    isSelected -> ThermalOrange
    else -> CharcoalBorder
  }

  Row(
    modifier = modifier
      .fillMaxWidth()
      .minimumInteractiveComponentSize()
      .clip(RoundedCornerShape(14.dp))
      .background(MaterialTheme.colorScheme.surfaceVariant)
      .border(1.5.dp, borderColor, RoundedCornerShape(14.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 12.dp)
      .testTag("printer_device_${device.id}"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(40.dp)
        .clip(RoundedCornerShape(10.dp))
        .background(
          if (isConnected) StatusConnected.copy(alpha = 0.16f)
          else MaterialTheme.colorScheme.primaryContainer,
        ),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = if (device.connectionType == ConnectionType.BLUETOOTH) {
          Icons.Rounded.Bluetooth
        } else {
          Icons.Rounded.Usb
        },
        contentDescription = device.connectionType.name,
        tint = if (isConnected) StatusConnected else ThermalOrange,
      )
    }

    Spacer(modifier = Modifier.width(14.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = device.name,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (device.subtitle.isNotBlank()) {
        Text(
          text = device.subtitle,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (isConnected) {
      Icon(
        imageVector = Icons.Rounded.CheckCircle,
        contentDescription = "Terhubung",
        tint = StatusConnected,
        modifier = Modifier.size(22.dp),
      )
    } else if (isSelected) {
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
      ) {
        Text(
          text = stringResource(R.string.printer_badge_saved),
          style = MaterialTheme.typography.labelSmall,
          color = ThermalOrange,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    } else if (device.isPaired) {
      Surface(
        shape = RoundedCornerShape(6.dp),
        color = CharcoalBorder,
      ) {
        Text(
          text = stringResource(R.string.printer_badge_paired),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }
  }
}
