package com.example.domain.printer

import com.example.data.model.PaperWidth
import com.example.domain.imaging.MonochromeRaster
import java.io.ByteArrayOutputStream
import kotlin.math.min

/**
 * Generates standard ESC/POS raster commands (GS v 0) compatible with 58mm and 80mm thermal printers.
 */
object EscPosEncoder {

  private const val MAX_ROWS_PER_BAND = 200

  /** 1.0 cm blank bottom margin on standard 203 DPI (8 dots/mm) thermal printers. */
  const val DEFAULT_BOTTOM_MARGIN_DOTS = 80

  fun encodeRasterPrintJob(
    raster: MonochromeRaster,
    paperWidth: PaperWidth,
    feedLines: Int,
    autoCut: Boolean,
    extraBottomMarginDots: Int = DEFAULT_BOTTOM_MARGIN_DOTS,
  ): ByteArray {
    val out = ByteArrayOutputStream()

    // 1. ESC @ - Initialize printer state
    out.write(byteArrayOf(0x1B, 0x40))

    // 2. Banded GS v 0 raster graphics (prevents Bluetooth/USB buffer overrun on large photos)
    val bytesPerRow = (raster.width + 7) / 8
    val xL = (bytesPerRow and 0xFF).toByte()
    val xH = ((bytesPerRow shr 8) and 0xFF).toByte()

    var currentRow = 0
    while (currentRow < raster.height) {
      val bandHeight = min(MAX_ROWS_PER_BAND, raster.height - currentRow)
      val yL = (bandHeight and 0xFF).toByte()
      val yH = ((bandHeight shr 8) and 0xFF).toByte()

      // GS v 0 m xL xH yL yH (m = 0 normal mode)
      out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00, xL, xH, yL, yH))
      val startOffset = currentRow * bytesPerRow
      val length = bandHeight * bytesPerRow
      out.write(raster.packedBytes, startOffset, length)

      currentRow += bandHeight
    }

    // 3. ESC J n - Add extra blank bottom margin (default 80 dots = ~1.0 cm at 203 DPI)
    val clampedMarginDots = extraBottomMarginDots.coerceIn(0, 255)
    if (clampedMarginDots > 0) {
      out.write(byteArrayOf(0x1B, 0x4A, clampedMarginDots.toByte()))
    }

    // 4. ESC d n - Feed paper lines after print so user can tear cleanly
    val clampedFeed = feedLines.coerceIn(0, 5)
    if (clampedFeed > 0) {
      out.write(byteArrayOf(0x1B, 0x64, clampedFeed.toByte()))
    }

    // 5. GS V 66 0 - Auto-cut command (80mm cutters only)
    if (paperWidth == PaperWidth.MM_80 && autoCut) {
      out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
    }

    return out.toByteArray()
  }
}
