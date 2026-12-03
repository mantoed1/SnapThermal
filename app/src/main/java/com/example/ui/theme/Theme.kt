package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SnapThermalDarkScheme = darkColorScheme(
  primary = ThermalOrange,
  onPrimary = TextPrimaryDark,
  primaryContainer = ThermalOrangeSoft,
  onPrimaryContainer = ThermalOrange,
  secondary = ReceiptPaperWhite,
  onSecondary = ReceiptInkBlack,
  background = CarbonBlack,
  onBackground = TextPrimaryDark,
  surface = CharcoalSurface,
  onSurface = TextPrimaryDark,
  surfaceVariant = CharcoalElevated,
  onSurfaceVariant = TextSecondaryDark,
  outline = CharcoalBorder,
  error = StatusDisconnected,
  onError = TextPrimaryDark,
)

private val SnapThermalShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(16.dp),
  large = RoundedCornerShape(24.dp),
)

@Composable
fun SnapThermalTheme(
  content: @Composable () -> Unit,
) {
  MaterialTheme(
    colorScheme = SnapThermalDarkScheme,
    typography = SnapThermalTypography,
    shapes = SnapThermalShapes,
    content = content,
  )
}
