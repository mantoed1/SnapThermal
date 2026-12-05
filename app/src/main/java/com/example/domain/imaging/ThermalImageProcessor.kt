package com.example.domain.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.camera.core.ImageProxy
import com.example.data.model.CaptureAspect
import com.example.data.model.DitheringMode
import com.example.data.model.PaperWidth
import com.example.data.model.PrintDensity
import com.example.data.model.PrinterSettings
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class MonochromeRaster(
  val width: Int,
  val height: Int,
  val packedBytes: ByteArray,
)

data class ThermalProcessedResult(
  val previewBitmap: Bitmap,
  val raster: MonochromeRaster,
)

data class DecodedCaptureResult(
  val workingBitmap: Bitmap,
  val originalJpegBytes: ByteArray? = null,
  val originalFallbackBitmap: Bitmap? = null,
  val rotationDegrees: Int = 0,
)

object ThermalImageProcessor {

  /**
   * Decodes an in-memory [ImageProxy] without writing anything to disk or MediaStore,
   * normalizes rotation & front-camera mirroring, crops to [aspect], and downscales to
   * at most [maxWidth] pixels wide to guarantee minimal RAM footprint.
   *
   * When [captureOriginal] is true, also returns the untouched color JPEG bytes (or fallback
   * color bitmap when the frame is not JPEG) along with [rotationDegrees] so the caller can
   * save the full-color original photo independently of the black-and-white thermal pipeline.
   */
  fun extractAndDecodeCapture(
    imageProxy: ImageProxy,
    isFrontCamera: Boolean,
    aspect: CaptureAspect,
    captureOriginal: Boolean,
    maxWidth: Int = PaperWidth.MM_80.dotWidth,
  ): DecodedCaptureResult {
    val rotationDegrees = imageProxy.imageInfo.rotationDegrees
    var capturedJpegBytes: ByteArray? = null
    var capturedFallbackBitmap: Bitmap? = null

    val rawBitmap = try {
      if (imageProxy.format == ImageFormat.JPEG && imageProxy.planes.isNotEmpty()) {
        val buffer = imageProxy.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)

        if (captureOriginal) {
          capturedJpegBytes = bytes
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

        val sampleSize = calculateInSampleSize(
          rawWidth = bounds.outWidth,
          rawHeight = bounds.outHeight,
          targetMinEdge = maxWidth * 2,
        )
        val decodeOpts = BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
          ?: imageProxy.toBitmap()
      } else {
        val bmp = imageProxy.toBitmap()
        if (captureOriginal) {
          capturedFallbackBitmap = bmp.copy(Bitmap.Config.ARGB_8888, false)
        }
        bmp
      }
    } finally {
      imageProxy.close()
    }

    val rotation = rotationDegrees.toFloat()
    val rotated = if (rotation != 0f || isFrontCamera) {
      val matrix = Matrix().apply {
        if (rotation != 0f) postRotate(rotation)
        if (isFrontCamera) postScale(-1f, 1f)
      }
      val transformed = Bitmap.createBitmap(
        rawBitmap,
        0,
        0,
        rawBitmap.width,
        rawBitmap.height,
        matrix,
        true,
      )
      if (transformed !== rawBitmap) {
        rawBitmap.recycle()
      }
      transformed
    } else {
      rawBitmap
    }

    // Center crop to match the viewfinder aspect ratio (3:4 or 1:1)
    val cropped = cropToAspect(rotated, aspect.ratio)
    if (cropped !== rotated) {
      rotated.recycle()
    }

    // Scale down proportionally to working resolution (max 576px wide)
    val workingBitmap = if (cropped.width != maxWidth) {
      val targetHeight = max(1, (cropped.height * (maxWidth.toFloat() / cropped.width)).roundToInt())
      val scaled = Bitmap.createScaledBitmap(cropped, maxWidth, targetHeight, true)
      if (scaled !== cropped) {
        cropped.recycle()
      }
      scaled
    } else {
      cropped
    }

    return DecodedCaptureResult(
      workingBitmap = workingBitmap,
      originalJpegBytes = capturedJpegBytes,
      originalFallbackBitmap = capturedFallbackBitmap,
      rotationDegrees = rotationDegrees,
    )
  }

  fun decodeNormalizedWorkingBitmap(
    imageProxy: ImageProxy,
    isFrontCamera: Boolean,
    aspect: CaptureAspect,
    maxWidth: Int = PaperWidth.MM_80.dotWidth,
  ): Bitmap = extractAndDecodeCapture(
    imageProxy = imageProxy,
    isFrontCamera = isFrontCamera,
    aspect = aspect,
    captureOriginal = false,
    maxWidth = maxWidth,
  ).workingBitmap

  /**
   * Decodes a user-selected gallery photo [uri] completely in memory (no temp file copies),
   * respecting EXIF orientation, flattening transparent PNG/WebP pixels onto white paper,
   * and scaling proportionally to fit [maxWidth] x [maxHeight] for thermal printing.
   */
  fun decodeWorkingBitmapFromUri(
    context: Context,
    uri: Uri,
    maxWidth: Int = PaperWidth.MM_80.dotWidth,
    maxHeight: Int = 2400,
  ): Bitmap {
    val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
          decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
          decoder.isMutableRequired = false
          val srcW = info.size.width.coerceAtLeast(1)
          val srcH = info.size.height.coerceAtLeast(1)
          val (targetW, targetH) = computeProportionalSize(srcW, srcH, maxWidth, maxHeight)
          decoder.setTargetSize(targetW, targetH)
        }
      }.getOrElse {
        decodeUriLegacy(context, uri, maxWidth, maxHeight)
      }
    } else {
      decodeUriLegacy(context, uri, maxWidth, maxHeight)
    }

    val (finalW, finalH) = computeProportionalSize(
      srcWidth = decoded.width.coerceAtLeast(1),
      srcHeight = decoded.height.coerceAtLeast(1),
      maxWidth = maxWidth,
      maxHeight = maxHeight,
    )

    val resized = if (decoded.width != finalW || decoded.height != finalH) {
      val scaled = Bitmap.createScaledBitmap(decoded, finalW, finalH, true)
      if (scaled !== decoded) {
        decoded.recycle()
      }
      scaled
    } else {
      decoded
    }

    // Flatten transparency onto solid white so transparent PNG logos print cleanly on white paper
    return if (resized.hasAlpha() || resized.config != Bitmap.Config.ARGB_8888) {
      val flattened = Bitmap.createBitmap(resized.width, resized.height, Bitmap.Config.ARGB_8888)
      val canvas = Canvas(flattened)
      canvas.drawColor(Color.WHITE)
      canvas.drawBitmap(resized, 0f, 0f, null)
      resized.recycle()
      flattened
    } else {
      resized
    }
  }

  private fun decodeUriLegacy(
    context: Context,
    uri: Uri,
    maxWidth: Int,
    maxHeight: Int,
  ): Bitmap {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    } ?: throw IOException("Gagal membuka gambar dari galeri")

    val sampleSize = calculateInSampleSize(
      rawWidth = bounds.outWidth.coerceAtLeast(1),
      rawHeight = bounds.outHeight.coerceAtLeast(1),
      targetMinEdge = maxWidth * 2,
    )

    val decodeOpts = BitmapFactory.Options().apply {
      inSampleSize = sampleSize
      inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val raw = resolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, decodeOpts)
    } ?: throw IOException("Format gambar tidak didukung")

    val exifOrientation = try {
      resolver.openInputStream(uri)?.use { stream ->
        ExifInterface(stream).getAttributeInt(
          ExifInterface.TAG_ORIENTATION,
          ExifInterface.ORIENTATION_NORMAL,
        )
      } ?: ExifInterface.ORIENTATION_NORMAL
    } catch (_: Exception) {
      ExifInterface.ORIENTATION_NORMAL
    }

    val matrix = exifOrientationMatrix(exifOrientation)
    val oriented = if (matrix != null) {
      val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
      if (transformed !== raw) {
        raw.recycle()
      }
      transformed
    } else {
      raw
    }

    val (targetW, targetH) = computeProportionalSize(
      srcWidth = oriented.width.coerceAtLeast(1),
      srcHeight = oriented.height.coerceAtLeast(1),
      maxWidth = maxWidth,
      maxHeight = maxHeight,
    )
    return if (oriented.width != targetW || oriented.height != targetH) {
      val scaled = Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
      if (scaled !== oriented) {
        oriented.recycle()
      }
      scaled
    } else {
      oriented
    }
  }

  private fun computeProportionalSize(
    srcWidth: Int,
    srcHeight: Int,
    maxWidth: Int,
    maxHeight: Int,
  ): Pair<Int, Int> {
    var targetW = maxWidth
    var targetH = max(1, (srcHeight * (targetW.toFloat() / srcWidth)).roundToInt())
    if (targetH > maxHeight) {
      targetH = maxHeight
      targetW = max(1, (srcWidth * (targetH.toFloat() / srcHeight)).roundToInt())
    }
    return targetW to targetH
  }

  private fun exifOrientationMatrix(orientation: Int): Matrix? {
    val matrix = Matrix()
    when (orientation) {
      ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
      ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
      ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
        matrix.setRotate(180f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_TRANSPOSE -> {
        matrix.setRotate(90f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
      ExifInterface.ORIENTATION_TRANSVERSE -> {
        matrix.setRotate(-90f)
        matrix.postScale(-1f, 1f)
      }
      ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
      else -> return null
    }
    return matrix
  }

  /**
   * Scales [sourceBitmap] to [paperWidth.dotWidth], computes grayscale luminance
   * (Y = 0.299R + 0.587G + 0.114B), applies brightness/contrast/density calibration,
   * performs Floyd-Steinberg dithering or binary thresholding, optionally stamps a
   * crisp 1-bit footer, and packs 8 pixels per byte for ESC/POS GS v 0.
   */
  fun processForThermalPrint(
    sourceBitmap: Bitmap,
    paperWidth: PaperWidth,
    ditheringMode: DitheringMode,
    printDensity: PrintDensity,
    brightness: Float,
    contrast: Float,
    includeTimestamp: Boolean,
    watermarkNote: String,
    timestampMillis: Long = System.currentTimeMillis(),
  ): ThermalProcessedResult {
    val targetWidth = paperWidth.dotWidth
    val targetHeight = max(
      1,
      (sourceBitmap.height * (targetWidth.toFloat() / sourceBitmap.width)).roundToInt(),
    )

    val scaled = if (sourceBitmap.width != targetWidth || sourceBitmap.height != targetHeight) {
      Bitmap.createScaledBitmap(sourceBitmap, targetWidth, targetHeight, true)
    } else {
      sourceBitmap
    }

    val argb = IntArray(targetWidth * targetHeight)
    scaled.getPixels(argb, 0, targetWidth, 0, 0, targetWidth, targetHeight)
    if (scaled !== sourceBitmap) {
      scaled.recycle()
    }

    val densityBias = when (printDensity) {
      PrintDensity.LIGHT -> 18f
      PrintDensity.MEDIUM -> 0f
      PrintDensity.DARK -> -22f
    }

    val lum = FloatArray(targetWidth * targetHeight)
    for (i in argb.indices) {
      val px = argb[i]
      val r = (px shr 16) and 0xFF
      val g = (px shr 8) and 0xFF
      val b = px and 0xFF
      val y = 0.299f * r + 0.587f * g + 0.114f * b
      val adjusted = ((y - 128f) * contrast + 128f + brightness + densityBias)
      lum[i] = adjusted.coerceIn(0f, 255f)
    }

    val blackDots = BooleanArray(targetWidth * targetHeight)
    when (ditheringMode) {
      DitheringMode.FLOYD_STEINBERG -> {
        for (y in 0 until targetHeight) {
          val rowOffset = y * targetWidth
          for (x in 0 until targetWidth) {
            val idx = rowOffset + x
            val oldVal = lum[idx]
            val newVal = if (oldVal < 128f) 0f else 255f
            blackDots[idx] = newVal == 0f
            val err = oldVal - newVal

            if (x + 1 < targetWidth) {
              lum[idx + 1] = (lum[idx + 1] + err * (7f / 16f)).coerceIn(0f, 255f)
            }
            if (y + 1 < targetHeight) {
              val nextRow = (y + 1) * targetWidth
              if (x - 1 >= 0) {
                lum[nextRow + x - 1] = (lum[nextRow + x - 1] + err * (3f / 16f)).coerceIn(0f, 255f)
              }
              lum[nextRow + x] = (lum[nextRow + x] + err * (5f / 16f)).coerceIn(0f, 255f)
              if (x + 1 < targetWidth) {
                lum[nextRow + x + 1] = (lum[nextRow + x + 1] + err * (1f / 16f)).coerceIn(0f, 255f)
              }
            }
          }
        }
      }

      DitheringMode.THRESHOLD -> {
        for (i in lum.indices) {
          blackDots[i] = lum[i] < 128f
        }
      }
    }

    val footerLines = buildFooterLines(includeTimestamp, watermarkNote, timestampMillis)
    val footerHeight = if (footerLines.isEmpty()) 0 else {
      val lineHeight = if (paperWidth == PaperWidth.MM_80) 28 else 22
      16 + footerLines.size * lineHeight + 12
    }

    val totalHeight = targetHeight + footerHeight
    val previewPixels = IntArray(targetWidth * totalHeight)
    val finalBlackDots = if (footerHeight == 0) {
      blackDots
    } else {
      BooleanArray(targetWidth * totalHeight).also { dest ->
        System.arraycopy(blackDots, 0, dest, 0, blackDots.size)
        stampFooterIntoDots(
          dest = dest,
          width = targetWidth,
          startY = targetHeight,
          footerHeight = footerHeight,
          lines = footerLines,
          isWide = paperWidth == PaperWidth.MM_80,
        )
      }
    }

    for (i in finalBlackDots.indices) {
      previewPixels[i] = if (finalBlackDots[i]) Color.BLACK else Color.WHITE
    }

    val previewBitmap = Bitmap.createBitmap(targetWidth, totalHeight, Bitmap.Config.ARGB_8888)
    previewBitmap.setPixels(previewPixels, 0, targetWidth, 0, 0, targetWidth, totalHeight)

    val packedBytes = packDotsToEscPosBytes(finalBlackDots, targetWidth, totalHeight)
    return ThermalProcessedResult(
      previewBitmap = previewBitmap,
      raster = MonochromeRaster(
        width = targetWidth,
        height = totalHeight,
        packedBytes = packedBytes,
      ),
    )
  }

  /**
   * Packs 8 horizontal pixels per byte (MSB = leftmost pixel, 1 = black/heat, 0 = white).
   */
  fun packDotsToEscPosBytes(
    blackDots: BooleanArray,
    width: Int,
    height: Int,
  ): ByteArray {
    val bytesPerRow = (width + 7) / 8
    val out = ByteArray(bytesPerRow * height)
    for (y in 0 until height) {
      val srcRow = y * width
      val dstRow = y * bytesPerRow
      for (xByte in 0 until bytesPerRow) {
        var b = 0
        val xBase = xByte * 8
        for (bit in 0 until 8) {
          val x = xBase + bit
          if (x < width && blackDots[srcRow + x]) {
            b = b or (1 shl (7 - bit))
          }
        }
        out[dstRow + xByte] = b.toByte()
      }
    }
    return out
  }

  /**
   * Builds a crisp calibration Test Print raster matching the selected paper width.
   */
  fun buildTestPrintRaster(settings: PrinterSettings): MonochromeRaster {
    val width = settings.paperWidth.dotWidth
    val height = 260
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(Color.WHITE)

    val paint = Paint().apply {
      color = Color.BLACK
      isAntiAlias = false
      typeface = Typeface.MONOSPACE
    }

    // Outer frame border
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 3f
    canvas.drawRect(2f, 2f, width - 3f, height - 3f, paint)

    // Title & specs
    paint.style = Paint.Style.FILL
    paint.textSize = if (settings.paperWidth == PaperWidth.MM_80) 28f else 22f
    paint.isFakeBoldText = true
    canvas.drawText("SNAPTHERMAL TEST", 16f, 38f, paint)

    paint.isFakeBoldText = false
    paint.textSize = if (settings.paperWidth == PaperWidth.MM_80) 20f else 16f
    canvas.drawText(
      "Kertas: ${settings.paperWidth.mm}mm (${width} dots)",
      16f,
      70f,
      paint,
    )
    canvas.drawText(
      "Dither: ${settings.ditheringMode.name}",
      16f,
      96f,
      paint,
    )
    canvas.drawText(
      "Density: ${settings.printDensity.name} | Feed: ${settings.feedLines}",
      16f,
      122f,
      paint,
    )

    // Width ruler ticks
    val rulerY = 148f
    canvas.drawLine(16f, rulerY, (width - 16).toFloat(), rulerY, paint)
    var tickX = 16
    while (tickX <= width - 16) {
      val tickH = if ((tickX - 16) % 64 == 0) 14f else 7f
      canvas.drawLine(tickX.toFloat(), rulerY - tickH, tickX.toFloat(), rulerY, paint)
      tickX += 16
    }

    // Dithered gradient strip to verify Floyd-Steinberg calibration
    val pixels = IntArray(width * height)
    bmp.getPixels(pixels, 0, width, 0, 0, width, height)
    bmp.recycle()

    val blackDots = BooleanArray(width * height) { idx ->
      val y = idx / width
      val x = idx % width
      if (y in 176..226 && x in 16 until (width - 16)) {
        // Checkerboard + gradient blocks
        val norm = (x - 16).toFloat() / (width - 32).coerceAtLeast(1)
        val threshold = ((x * 7 + y * 13) % 16) / 16f
        norm > threshold
      } else {
        Color.red(pixels[idx]) < 128
      }
    }

    val packed = packDotsToEscPosBytes(blackDots, width, height)
    return MonochromeRaster(width = width, height = height, packedBytes = packed)
  }

  private fun buildFooterLines(
    includeTimestamp: Boolean,
    watermarkNote: String,
    timestampMillis: Long,
  ): List<String> {
    val lines = mutableListOf<String>()
    val cleanNote = watermarkNote.trim().take(36)
    if (cleanNote.isNotEmpty()) {
      lines.add(cleanNote)
    }
    if (includeTimestamp) {
      val fmt = SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.getDefault())
      lines.add(fmt.format(Date(timestampMillis)))
    }
    return lines
  }

  private fun stampFooterIntoDots(
    dest: BooleanArray,
    width: Int,
    startY: Int,
    footerHeight: Int,
    lines: List<String>,
    isWide: Boolean,
  ) {
    val footerBmp = Bitmap.createBitmap(width, footerHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(footerBmp)
    canvas.drawColor(Color.WHITE)

    val linePaint = Paint().apply {
      color = Color.BLACK
      strokeWidth = 2f
    }
    // Subtle dashed separator line
    var x = 8f
    while (x < width - 8) {
      canvas.drawLine(x, 6f, min(x + 8f, width - 8f), 6f, linePaint)
      x += 14f
    }

    val textPaint = Paint().apply {
      color = Color.BLACK
      isAntiAlias = false
      typeface = Typeface.MONOSPACE
      textSize = if (isWide) 21f else 17f
      textAlign = Paint.Align.CENTER
    }

    val stepY = if (isWide) 28f else 22f
    var cursorY = 30f
    lines.forEach { line ->
      canvas.drawText(line, width / 2f, cursorY, textPaint)
      cursorY += stepY
    }

    val pixels = IntArray(width * footerHeight)
    footerBmp.getPixels(pixels, 0, width, 0, 0, width, footerHeight)
    footerBmp.recycle()

    val offset = startY * width
    for (i in pixels.indices) {
      dest[offset + i] = Color.red(pixels[i]) < 160
    }
  }

  private fun cropToAspect(src: Bitmap, targetAspect: Float): Bitmap {
    val srcWidth = src.width
    val srcHeight = src.height
    val srcAspect = srcWidth.toFloat() / srcHeight.toFloat()

    return if (kotlin.math.abs(srcAspect - targetAspect) < 0.01f) {
      src
    } else if (srcAspect > targetAspect) {
      val newWidth = max(1, (srcHeight * targetAspect).roundToInt())
      val xOffset = (srcWidth - newWidth) / 2
      Bitmap.createBitmap(src, xOffset, 0, newWidth, srcHeight)
    } else {
      val newHeight = max(1, (srcWidth / targetAspect).roundToInt())
      val yOffset = (srcHeight - newHeight) / 2
      Bitmap.createBitmap(src, 0, yOffset, srcWidth, newHeight)
    }
  }

  private fun calculateInSampleSize(
    rawWidth: Int,
    rawHeight: Int,
    targetMinEdge: Int,
  ): Int {
    var inSampleSize = 1
    if (rawWidth > targetMinEdge && rawHeight > targetMinEdge) {
      val halfWidth = rawWidth / 2
      val halfHeight = rawHeight / 2
      while (halfWidth / inSampleSize >= targetMinEdge &&
        halfHeight / inSampleSize >= targetMinEdge
      ) {
        inSampleSize *= 2
      }
    }
    return inSampleSize
  }
}
