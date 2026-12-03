package com.example

import com.example.data.model.PaperWidth
import com.example.domain.imaging.MonochromeRaster
import com.example.domain.imaging.ThermalImageProcessor
import com.example.domain.printer.EscPosEncoder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalImageAndEscPosTest {

  @Test
  fun `packDotsToEscPosBytes packs 8 horizontal pixels MSB first`() {
    // Pattern: 1010_0101 -> 0xA5, 1111_0000 -> 0xF0
    val dots = booleanArrayOf(
      true, false, true, false, false, true, false, true,
      true, true, true, true, false, false, false, false,
    )
    val packed = ThermalImageProcessor.packDotsToEscPosBytes(dots, width = 16, height = 1)
    assertArrayEquals(byteArrayOf(0xA5.toByte(), 0xF0.toByte()), packed)
  }

  @Test
  fun `encodeRasterPrintJob emits ESC init, GS v 0 header, feed lines, and 80mm auto-cut`() {
    val width = PaperWidth.MM_80.dotWidth // 576 dots = 72 bytes/row
    val height = 4
    val raster = MonochromeRaster(
      width = width,
      height = height,
      packedBytes = ByteArray((width / 8) * height) { 0x55 },
    )

    val bytes = EscPosEncoder.encodeRasterPrintJob(
      raster = raster,
      paperWidth = PaperWidth.MM_80,
      feedLines = 3,
      autoCut = true,
    )

    // Starts with ESC @
    assertEquals(0x1B.toByte(), bytes[0])
    assertEquals(0x40.toByte(), bytes[1])

    // GS v 0 m xL xH yL yH (72 bytes/row = 0x48, 0x00; 4 rows = 0x04, 0x00)
    assertEquals(0x1D.toByte(), bytes[2])
    assertEquals(0x76.toByte(), bytes[3])
    assertEquals(0x30.toByte(), bytes[4])
    assertEquals(0x00.toByte(), bytes[5])
    assertEquals(72.toByte(), bytes[6])
    assertEquals(0.toByte(), bytes[7])
    assertEquals(4.toByte(), bytes[8])
    assertEquals(0.toByte(), bytes[9])

    // Ends with ESC d 3 then GS V 66 0
    val n = bytes.size
    assertEquals(0x1B.toByte(), bytes[n - 7])
    assertEquals(0x64.toByte(), bytes[n - 6])
    assertEquals(3.toByte(), bytes[n - 5])
    assertEquals(0x1D.toByte(), bytes[n - 4])
    assertEquals(0x56.toByte(), bytes[n - 3])
    assertEquals(0x42.toByte(), bytes[n - 2])
    assertEquals(0x00.toByte(), bytes[n - 1])
  }

  @Test
  fun `encodeRasterPrintJob omits auto-cut for 58mm paper even if requested`() {
    val width = PaperWidth.MM_58.dotWidth // 384 dots = 48 bytes/row
    val raster = MonochromeRaster(
      width = width,
      height = 2,
      packedBytes = ByteArray((width / 8) * 2),
    )

    val bytes = EscPosEncoder.encodeRasterPrintJob(
      raster = raster,
      paperWidth = PaperWidth.MM_58,
      feedLines = 2,
      autoCut = true,
    )

    // Ends with ESC d 2 (no GS V 66 0)
    val n = bytes.size
    assertEquals(0x1B.toByte(), bytes[n - 3])
    assertEquals(0x64.toByte(), bytes[n - 2])
    assertEquals(2.toByte(), bytes[n - 1])
    assertFalse(bytes.size >= 4 && bytes[n - 4] == 0x1D.toByte() && bytes[n - 3] == 0x56.toByte())
    assertTrue(bytes.size == 2 + 8 + (48 * 2) + 3)
  }
}
